package com.jobtrackr.matcher.service;

import com.jobtrackr.ai.llm.BulletRewrite;
import com.jobtrackr.ai.llm.LlmClient;
import com.jobtrackr.ai.llm.RewriteRequest;
import com.jobtrackr.ai.skills.SkillLexicon;
import com.jobtrackr.jd.service.JobDescriptionService;
import com.jobtrackr.jd.service.JobDescriptionView;
import com.jobtrackr.matcher.domain.MatchReport;
import com.jobtrackr.matcher.domain.RewriteSuggestion;
import com.jobtrackr.matcher.guard.HallucinationGuard;
import com.jobtrackr.matcher.repository.MatchReportRepository;
import com.jobtrackr.matcher.repository.RewriteSuggestionRepository;
import com.jobtrackr.matcher.repository.SimilarityRepository;
import com.jobtrackr.matcher.scoring.BestMatch;
import com.jobtrackr.matcher.scoring.MatchResult;
import com.jobtrackr.matcher.scoring.MatchResult.RewriteCandidate;
import com.jobtrackr.matcher.scoring.MatchScorer;
import com.jobtrackr.resume.service.ResumeService;
import com.jobtrackr.resume.service.ResumeVersionView;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Async matcher pipeline:
 * <ol>
 *   <li>pgvector: nearest resume chunk / bullet for every JD requirement</li>
 *   <li>score skills / experience / keywords, find missing and undersold skills</li>
 *   <li>pick the weakest bullets and send only those (plus their target requirements) to the LLM</li>
 *   <li>run every rewrite through the hallucination guard; store as PENDING or BLOCKED</li>
 * </ol>
 * The LLM step is best-effort: if it fails, the report is still DONE with scores and a note.
 */
@Component
public class MatchReportProcessor {

    private static final Logger log = LoggerFactory.getLogger(MatchReportProcessor.class);

    private final MatchReportRepository reports;
    private final RewriteSuggestionRepository suggestions;
    private final SimilarityRepository similarity;
    private final JobDescriptionService jobDescriptions;
    private final ResumeService resumes;
    private final MatchScorer scorer;
    private final HallucinationGuard guard;
    private final LlmClient llmClient;
    private final SkillLexicon lexicon;
    private final TransactionTemplate tx;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public MatchReportProcessor(MatchReportRepository reports, RewriteSuggestionRepository suggestions,
            SimilarityRepository similarity, JobDescriptionService jobDescriptions, ResumeService resumes,
            MatchScorer scorer, HallucinationGuard guard, LlmClient llmClient, SkillLexicon lexicon,
            TransactionTemplate tx, JsonMapper jsonMapper, Clock clock) {
        this.reports = reports;
        this.suggestions = suggestions;
        this.similarity = similarity;
        this.jobDescriptions = jobDescriptions;
        this.resumes = resumes;
        this.scorer = scorer;
        this.guard = guard;
        this.llmClient = llmClient;
        this.lexicon = lexicon;
        this.tx = tx;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public void process(UUID reportId) {
        MatchReport claimed = tx.execute(status -> reports.findById(reportId)
                .filter(MatchReport::startProcessing)
                .orElse(null));
        if (claimed == null) {
            log.debug("Match report {} already processed or deleted; skipping", reportId);
            return;
        }
        try {
            UUID userId = claimed.getUserId();
            JobDescriptionView jd = jobDescriptions.getView(userId, claimed.getJobDescriptionId());
            ResumeVersionView resume = resumes.getVersionView(userId, claimed.getResumeVersionId());
            Map<UUID, BestMatch> best = similarity.bestMatches(jd.id(), resume.id());
            MatchResult result = scorer.score(jd.requirements(), resume.chunks(), best);

            String resumeText = resume.chunks().stream().map(ResumeVersionView.ChunkView::text)
                    .collect(Collectors.joining("\n"));
            List<RewriteSuggestion> drafts = new ArrayList<>();
            String note = suggestRewrites(reportId, jd, result.rewriteCandidates(), resumeText, drafts);
            String detailsJson = jsonMapper.writeValueAsString(result.details());

            tx.executeWithoutResult(status -> {
                MatchReport report = reports.findById(reportId).orElseThrow();
                suggestions.deleteAllByMatchReportId(reportId); // idempotent on redelivery
                suggestions.saveAll(drafts);
                report.complete(result.overallScore(), result.skillsScore(), result.experienceScore(),
                        result.keywordScore(), detailsJson, note, clock.instant());
            });
            log.info("Match report {} done: score {} with {} suggestion(s)", reportId, result.overallScore(), drafts.size());
        } catch (RuntimeException e) {
            log.error("Match report {} failed", reportId, e);
            tx.executeWithoutResult(status -> reports.findById(reportId)
                    .ifPresent(r -> r.fail("Could not compute the match. Please try again.", clock.instant())));
        }
    }

    /** Fills {@code out} with guarded suggestions and returns a user-facing note (or null). */
    private String suggestRewrites(UUID reportId, JobDescriptionView jd, List<RewriteCandidate> candidates,
            String resumeText, List<RewriteSuggestion> out) {
        if (!llmClient.supportsRewrites()) {
            return "Bullet rewrites need a chat model. Set JOBTRACKR_CHAT_PROVIDER (e.g. anthropic) to enable them.";
        }
        if (candidates.isEmpty()) {
            return "No weak bullets found: nothing to rewrite.";
        }
        List<String> allowed = new ArrayList<>(lexicon.find(resumeText));
        RewriteRequest request = new RewriteRequest(jd.roleTitle(),
                candidates.stream().map(c -> new RewriteRequest.BulletInput(c.chunkId().toString(), c.text(),
                        c.targetRequirements())).toList(),
                allowed);
        List<BulletRewrite> rewrites;
        try {
            rewrites = llmClient.rewriteBullets(request);
        } catch (RuntimeException e) {
            log.warn("Rewrite suggestions failed for report {}: {}", reportId, e.getMessage());
            return "Rewrite suggestions are unavailable right now; the scores above are still valid.";
        }

        Map<String, RewriteCandidate> byId = candidates.stream()
                .collect(Collectors.toMap(c -> c.chunkId().toString(), Function.identity()));
        Set<String> seen = new HashSet<>();
        for (BulletRewrite rewrite : rewrites) {
            RewriteCandidate candidate = rewrite == null ? null : byId.get(rewrite.id());
            if (candidate == null || !seen.add(rewrite.id())) {
                continue; // ignore ids we didn't ask about, and duplicates
            }
            HallucinationGuard.GuardResult verdict = guard.check(candidate.text(), rewrite.rewrittenText(), resumeText);
            out.add(new RewriteSuggestion(reportId, candidate.chunkId(), candidate.text(),
                    rewrite.rewrittenText() == null ? "" : rewrite.rewrittenText().strip(), rewrite.reason(),
                    String.join("; ", candidate.targetRequirements()), verdict.allowed(), verdict.reason()));
        }
        return out.isEmpty() ? "The model found nothing to improve honestly." : null;
    }
}
