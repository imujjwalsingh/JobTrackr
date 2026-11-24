package com.jobtrackr.matcher.scoring;

import com.jobtrackr.ai.skills.SkillLexicon;
import com.jobtrackr.jd.service.JobDescriptionView.RequirementView;
import com.jobtrackr.matcher.scoring.MatchResult.MatchDetails;
import com.jobtrackr.matcher.scoring.MatchResult.RequirementMatch;
import com.jobtrackr.matcher.scoring.MatchResult.RewriteCandidate;
import com.jobtrackr.resume.service.ResumeVersionView.ChunkView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Pure scoring logic (no I/O), so it is unit-tested directly.
 *
 * <p>Skills combine two signals: keyword evidence (is the skill named in a bullet, or only in the skills
 * list?) and semantic similarity. Responsibilities are judged by semantic similarity alone.
 * <pre>
 * skills      = weighted credit over skill requirements (required 1.0, nice-to-have 0.5;
 *               MATCHED 1, UNDERSOLD 0.6, MISSING 0)
 * experience  = weighted mean over responsibilities of clamp((sim - weak) / (strong - weak), 0, 1)
 * keywords    = share of JD skill names that appear anywhere in the resume (what an ATS checks)
 * overall     = 0.5 * skills + 0.3 * experience + 0.2 * keywords
 * </pre>
 */
@Component
public class MatchScorer {

    private static final double UNDERSOLD_CREDIT = 0.6;
    private static final double NICE_TO_HAVE_WEIGHT = 0.5;

    private final SkillLexicon lexicon;
    private final MatcherProperties properties;

    public MatchScorer(SkillLexicon lexicon, MatcherProperties properties) {
        this.lexicon = lexicon;
        this.properties = properties;
    }

    public MatchResult score(List<RequirementView> requirements, List<ChunkView> chunks, Map<UUID, BestMatch> best) {
        Map<UUID, ChunkView> chunksById = chunks.stream().collect(Collectors.toMap(ChunkView::id, Function.identity()));
        List<ChunkView> experienceChunks = chunks.stream().filter(c -> !c.skillsLine()).toList();
        List<ChunkView> skillsLines = chunks.stream().filter(ChunkView::skillsLine).toList();
        String allText = chunks.stream().map(ChunkView::text).collect(Collectors.joining("\n"));

        List<RequirementMatch> matches = new ArrayList<>();
        Map<UUID, List<String>> rewriteTargets = new LinkedHashMap<>();
        Map<UUID, Double> rewritePriority = new LinkedHashMap<>();

        for (RequirementView req : requirements) {
            BestMatch match = best.get(req.id());
            double similarity = match == null ? 0 : match.similarity();
            RequirementMatch result = req.skill()
                    ? scoreSkill(req, match, experienceChunks, skillsLines, chunksById)
                    : scoreResponsibility(req, match, chunksById);
            matches.add(result);

            boolean needsRewrite = result.status() == RequirementStatus.WEAK
                    || result.status() == RequirementStatus.UNDERSOLD;
            if (needsRewrite && match != null && match.bulletId() != null) {
                String target = req.skill() ? "Show hands-on use of " + req.skillName() : req.text();
                rewriteTargets.computeIfAbsent(match.bulletId(), id -> new ArrayList<>()).add(target);
                // Required requirements and lower similarity first: that's where a rewrite helps most.
                double priority = (req.required() ? 1.0 : 0.5) + (1 - similarity);
                rewritePriority.merge(match.bulletId(), priority, Double::sum);
            }
        }

        int skillsScore = skillsScore(matches);
        int experienceScore = experienceScore(matches);
        int keywordScore = keywordScore(requirements, allText);
        int overall = (int) Math.round(0.5 * skillsScore + 0.3 * experienceScore + 0.2 * keywordScore);

        List<RewriteCandidate> candidates = rewriteTargets.entrySet().stream()
                .sorted(Comparator.comparingDouble((Map.Entry<UUID, List<String>> e) -> rewritePriority.get(e.getKey()))
                        .reversed())
                .limit(properties.maxRewriteBullets())
                .filter(e -> chunksById.containsKey(e.getKey()))
                .map(e -> new RewriteCandidate(e.getKey(), chunksById.get(e.getKey()).text(), List.copyOf(e.getValue())))
                .toList();

        MatchDetails details = new MatchDetails(matches, skillNames(matches, RequirementStatus.MISSING),
                skillNames(matches, RequirementStatus.UNDERSOLD));
        return new MatchResult(overall, skillsScore, experienceScore, keywordScore, details, candidates);
    }

    private RequirementMatch scoreSkill(RequirementView req, BestMatch match, List<ChunkView> experienceChunks,
            List<ChunkView> skillsLines, Map<UUID, ChunkView> chunksById) {
        double similarity = match == null ? 0 : match.similarity();
        Optional<ChunkView> usedIn = experienceChunks.stream()
                .filter(c -> lexicon.mentions(c.text(), req.skillName()))
                .findFirst();
        if (usedIn.isPresent()) {
            return result(req, RequirementStatus.MATCHED, similarity, usedIn.get(), true);
        }
        Optional<ChunkView> listedIn = skillsLines.stream()
                .filter(c -> lexicon.mentions(c.text(), req.skillName()))
                .findFirst();
        if (listedIn.isPresent()) {
            return result(req, RequirementStatus.UNDERSOLD, similarity, listedIn.get(), true);
        }
        if (match != null && similarity >= properties.strongSimilarity()) {
            return result(req, RequirementStatus.MATCHED, similarity, chunksById.get(match.chunkId()), false);
        }
        return result(req, RequirementStatus.MISSING, similarity, null, false);
    }

    private RequirementMatch scoreResponsibility(RequirementView req, BestMatch match, Map<UUID, ChunkView> chunksById) {
        if (match == null) {
            return result(req, RequirementStatus.MISSING, 0, null, false);
        }
        double similarity = match.similarity();
        RequirementStatus status = similarity >= properties.strongSimilarity() ? RequirementStatus.MATCHED
                : similarity >= properties.weakSimilarity() ? RequirementStatus.WEAK
                : RequirementStatus.MISSING;
        ChunkView evidence = status == RequirementStatus.MISSING ? null : chunksById.get(match.chunkId());
        return result(req, status, similarity, evidence, false);
    }

    private int skillsScore(List<RequirementMatch> matches) {
        double total = 0;
        double earned = 0;
        for (RequirementMatch m : matches) {
            if (!m.skill()) {
                continue;
            }
            double weight = m.required() ? 1.0 : NICE_TO_HAVE_WEIGHT;
            total += weight;
            earned += weight * switch (m.status()) {
                case MATCHED -> 1.0;
                case UNDERSOLD -> UNDERSOLD_CREDIT;
                default -> 0.0;
            };
        }
        return total == 0 ? 100 : (int) Math.round(100 * earned / total);
    }

    private int experienceScore(List<RequirementMatch> matches) {
        double span = properties.strongSimilarity() - properties.weakSimilarity();
        double total = 0;
        double earned = 0;
        for (RequirementMatch m : matches) {
            if (m.skill()) {
                continue;
            }
            double weight = m.required() ? 1.0 : NICE_TO_HAVE_WEIGHT;
            total += weight;
            earned += weight * Math.max(0, Math.min(1, (m.similarity() - properties.weakSimilarity()) / span));
        }
        return total == 0 ? 100 : (int) Math.round(100 * earned / total);
    }

    private int keywordScore(List<RequirementView> requirements, String resumeText) {
        Set<String> skills = requirements.stream()
                .filter(RequirementView::skill)
                .map(RequirementView::skillName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (skills.isEmpty()) {
            return 100;
        }
        long present = skills.stream().filter(s -> lexicon.mentions(resumeText, s)).count();
        return (int) Math.round(100.0 * present / skills.size());
    }

    private static List<String> skillNames(List<RequirementMatch> matches, RequirementStatus status) {
        return matches.stream()
                .filter(m -> m.skill() && m.status() == status)
                .sorted(Comparator.comparing(RequirementMatch::required).reversed())
                .map(RequirementMatch::text)
                .toList();
    }

    private static RequirementMatch result(RequirementView req, RequirementStatus status, double similarity,
            ChunkView evidence, boolean keyword) {
        return new RequirementMatch(req.id(), req.text(), req.skill(), req.required(), status,
                Math.round(similarity * 1000) / 1000.0,
                evidence == null ? null : evidence.id(), evidence == null ? null : evidence.text(), keyword);
    }
}
