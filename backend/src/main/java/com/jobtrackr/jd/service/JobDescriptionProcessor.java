package com.jobtrackr.jd.service;

import com.jobtrackr.ai.AiProperties;
import com.jobtrackr.ai.embedding.EmbeddingClient;
import com.jobtrackr.ai.llm.JdExtraction;
import com.jobtrackr.ai.llm.LlmClient;
import com.jobtrackr.jd.domain.JdRequirement;
import com.jobtrackr.jd.domain.JobDescription;
import com.jobtrackr.jd.fetch.HtmlTextExtractor;
import com.jobtrackr.jd.fetch.JdImportException;
import com.jobtrackr.jd.fetch.SafeUrlFetcher;
import com.jobtrackr.jd.repository.JdRequirementRepository;
import com.jobtrackr.jd.repository.JobDescriptionRepository;
import com.jobtrackr.jd.repository.RequirementEmbeddingRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * The async worker behind JD import. Note the transaction boundaries: short transactions to claim and to
 * store results, and the slow network calls (page fetch, LLM, embeddings) in between with no DB transaction
 * open, so we never hold a pooled connection for seconds while waiting on a remote API.
 */
@Component
public class JobDescriptionProcessor {

    private static final Logger log = LoggerFactory.getLogger(JobDescriptionProcessor.class);
    private static final int MIN_FETCHED_CHARS = 300;

    private final JobDescriptionRepository jobDescriptions;
    private final JdRequirementRepository requirements;
    private final RequirementEmbeddingRepository embeddingsRepository;
    private final RequirementBuilder requirementBuilder;
    private final SafeUrlFetcher urlFetcher;
    private final LlmClient llmClient;
    private final EmbeddingClient embeddingClient;
    private final TransactionTemplate tx;
    private final JsonMapper jsonMapper;
    private final AiProperties aiProperties;
    private final Clock clock;

    public JobDescriptionProcessor(JobDescriptionRepository jobDescriptions, JdRequirementRepository requirements,
            RequirementEmbeddingRepository embeddingsRepository, RequirementBuilder requirementBuilder,
            SafeUrlFetcher urlFetcher, LlmClient llmClient, EmbeddingClient embeddingClient, TransactionTemplate tx,
            JsonMapper jsonMapper, AiProperties aiProperties, Clock clock) {
        this.jobDescriptions = jobDescriptions;
        this.requirements = requirements;
        this.embeddingsRepository = embeddingsRepository;
        this.requirementBuilder = requirementBuilder;
        this.urlFetcher = urlFetcher;
        this.llmClient = llmClient;
        this.embeddingClient = embeddingClient;
        this.tx = tx;
        this.jsonMapper = jsonMapper;
        this.aiProperties = aiProperties;
        this.clock = clock;
    }

    public void process(UUID jobDescriptionId) {
        Claimed claimed = tx.execute(status -> jobDescriptions.findById(jobDescriptionId)
                .filter(JobDescription::startProcessing)
                .map(jd -> new Claimed(jd.getSourceUrl(), jd.getRawText()))
                .orElse(null));
        if (claimed == null) {
            log.debug("Job description {} already processed or deleted; skipping", jobDescriptionId);
            return;
        }
        try {
            String text = claimed.rawText() != null ? claimed.rawText() : fetchText(claimed.url());
            JdExtraction extraction = llmClient.extractJobDescription(text);
            List<RequirementBuilder.Draft> drafts = requirementBuilder.build(extraction);
            if (drafts.isEmpty()) {
                throw new JdImportException("No skills or responsibilities were found in this job description.");
            }
            List<float[]> vectors = embeddingClient.embed(drafts.stream().map(RequirementBuilder.Draft::embeddingText).toList());
            String extractionJson = jsonMapper.writeValueAsString(extraction);

            tx.executeWithoutResult(status -> {
                JobDescription jd = jobDescriptions.findById(jobDescriptionId).orElseThrow();
                requirements.deleteAllByJobDescriptionId(jobDescriptionId); // idempotent on reprocessing
                List<JdRequirement> rows = new ArrayList<>(drafts.size());
                for (int i = 0; i < drafts.size(); i++) {
                    RequirementBuilder.Draft d = drafts.get(i);
                    rows.add(new JdRequirement(jobDescriptionId, i, d.category(), d.priority(), d.text(), d.skill()));
                }
                List<JdRequirement> saved = requirements.saveAllAndFlush(rows);
                embeddingsRepository.saveEmbeddings(saved.stream().map(JdRequirement::getId).toList(), vectors);
                jd.complete(text, extraction.roleTitle(), extraction.company(), extraction.location(),
                        extraction.minYearsExperience(), extractionJson, llmClient.name(), clock.instant());
            });
            log.info("Job description {} analysed by {}: {} requirements", jobDescriptionId, llmClient.name(), drafts.size());
        } catch (JdImportException e) {
            markFailed(jobDescriptionId, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Failed to process job description {}", jobDescriptionId, e);
            markFailed(jobDescriptionId, "Could not analyse the job description right now. Please retry later.");
        }
    }

    private String fetchText(String url) {
        String text = HtmlTextExtractor.toText(urlFetcher.fetchHtml(url));
        if (text.length() < MIN_FETCHED_CHARS) {
            throw new JdImportException("The page has too little text to analyse (it may need JavaScript or a login). "
                    + "Paste the job description text instead.");
        }
        return text.length() > aiProperties.jdMaxChars() ? text.substring(0, aiProperties.jdMaxChars()) : text;
    }

    private void markFailed(UUID id, String reason) {
        tx.executeWithoutResult(status -> jobDescriptions.findById(id).ifPresent(jd -> jd.fail(reason, clock.instant())));
    }

    private record Claimed(String url, String rawText) {
    }
}
