package com.jobtrackr.jd.service;

import com.jobtrackr.common.error.BadRequestException;
import com.jobtrackr.common.error.ConflictException;
import com.jobtrackr.common.error.NotFoundException;
import com.jobtrackr.common.events.EntityEvent;
import com.jobtrackr.common.events.EventPublisher;
import com.jobtrackr.common.events.Topics;
import com.jobtrackr.common.web.PageResponse;
import com.jobtrackr.jd.domain.JdStatus;
import com.jobtrackr.jd.domain.JobDescription;
import com.jobtrackr.jd.domain.RequirementCategory;
import com.jobtrackr.jd.domain.RequirementPriority;
import com.jobtrackr.jd.fetch.JdImportException;
import com.jobtrackr.jd.fetch.SafeUrlFetcher;
import com.jobtrackr.jd.repository.JdRequirementRepository;
import com.jobtrackr.jd.repository.JobDescriptionRepository;
import com.jobtrackr.jd.web.dto.ImportJobDescriptionRequest;
import com.jobtrackr.jd.web.dto.JobDescriptionResponse;
import com.jobtrackr.jd.web.dto.JobDescriptionSummary;
import com.jobtrackr.jd.web.dto.RequirementResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Import is asynchronous: the request only validates, stores a PENDING row and publishes an event (in the
 * same transaction, via the outbox). The slow parts (fetching the page, the LLM call, embeddings) run in
 * {@link JobDescriptionProcessor} and the client polls GET /{id} until READY or FAILED.
 */
@Service
@Transactional
public class JobDescriptionService {

    private final JobDescriptionRepository jobDescriptions;
    private final JdRequirementRepository requirements;
    private final EventPublisher events;
    private final SafeUrlFetcher urlFetcher;

    public JobDescriptionService(JobDescriptionRepository jobDescriptions, JdRequirementRepository requirements,
            EventPublisher events, SafeUrlFetcher urlFetcher) {
        this.jobDescriptions = jobDescriptions;
        this.requirements = requirements;
        this.events = events;
        this.urlFetcher = urlFetcher;
    }

    public JobDescriptionResponse importJobDescription(UUID userId, ImportJobDescriptionRequest request) {
        String url = blankToNull(request.url());
        String text = blankToNull(request.text());
        if (url == null && text == null) {
            throw new BadRequestException("JD_SOURCE_REQUIRED", "Provide the job description text or its URL");
        }
        if (url != null) {
            try {
                url = urlFetcher.validateSyntax(url).toString();
            } catch (JdImportException e) {
                throw new BadRequestException("INVALID_JD_URL", e.getMessage());
            }
        }
        JobDescription jd = jobDescriptions.save(new JobDescription(userId, url, text));
        events.publish(Topics.JD_IMPORTED, jd.getId().toString(), new EntityEvent(jd.getId(), userId));
        return toResponse(jd);
    }

    @Transactional(readOnly = true)
    public PageResponse<JobDescriptionSummary> list(UUID userId, Pageable pageable) {
        return PageResponse.from(jobDescriptions.findAllByUserId(userId, pageable).map(JobDescriptionSummary::from));
    }

    @Transactional(readOnly = true)
    public JobDescriptionResponse get(UUID userId, UUID id) {
        return toResponse(load(userId, id));
    }

    public JobDescriptionResponse retry(UUID userId, UUID id) {
        JobDescription jd = load(userId, id);
        if (jd.getStatus() != JdStatus.FAILED) {
            throw new ConflictException("JD_NOT_FAILED", "Only a failed import can be retried");
        }
        jd.resetForRetry();
        events.publish(Topics.JD_IMPORTED, jd.getId().toString(), new EntityEvent(jd.getId(), userId));
        return toResponse(jd);
    }

    public void delete(UUID userId, UUID id) {
        jobDescriptions.delete(load(userId, id));
    }

    // ---- Public API for other modules ----

    @Transactional(readOnly = true)
    public void assertOwned(UUID userId, UUID id) {
        if (!jobDescriptions.existsByIdAndUserId(id, userId)) {
            throw new NotFoundException("Job description", id);
        }
    }

    @Transactional(readOnly = true)
    public JobDescriptionView getView(UUID userId, UUID id) {
        JobDescription jd = load(userId, id);
        var views = requirements.findAllByJobDescriptionIdOrderByPosition(id).stream()
                .map(r -> new JobDescriptionView.RequirementView(r.getId(),
                        r.getCategory() == RequirementCategory.SKILL,
                        r.getPriority() == RequirementPriority.REQUIRED,
                        r.getText(), r.getSkill()))
                .toList();
        return new JobDescriptionView(jd.getId(), jd.getStatus() == JdStatus.READY, jd.getRoleTitle(),
                jd.getCompany(), views);
    }

    private JobDescription load(UUID userId, UUID id) {
        return jobDescriptions.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Job description", id));
    }

    private JobDescriptionResponse toResponse(JobDescription jd) {
        var reqs = jd.getId() == null ? java.util.List.<RequirementResponse>of()
                : requirements.findAllByJobDescriptionIdOrderByPosition(jd.getId()).stream()
                        .map(RequirementResponse::from)
                        .toList();
        return JobDescriptionResponse.from(jd, reqs);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
