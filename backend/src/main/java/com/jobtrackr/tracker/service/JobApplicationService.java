package com.jobtrackr.tracker.service;

import com.jobtrackr.common.error.BadRequestException;
import com.jobtrackr.common.error.ConflictException;
import com.jobtrackr.common.error.NotFoundException;
import com.jobtrackr.common.web.PageResponse;
import com.jobtrackr.tracker.domain.ApplicationDetails;
import com.jobtrackr.tracker.domain.ApplicationSource;
import com.jobtrackr.tracker.domain.JobApplication;
import com.jobtrackr.tracker.domain.Stage;
import com.jobtrackr.tracker.domain.StageHistory;
import com.jobtrackr.tracker.repository.JobApplicationRepository;
import com.jobtrackr.tracker.repository.StageHistoryRepository;
import com.jobtrackr.tracker.web.dto.BoardColumn;
import com.jobtrackr.tracker.web.dto.ChangeStageRequest;
import com.jobtrackr.tracker.web.dto.JobApplicationRequest;
import com.jobtrackr.tracker.web.dto.JobApplicationResponse;
import com.jobtrackr.tracker.web.dto.StageHistoryResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class JobApplicationService {

    private final JobApplicationRepository applications;
    private final StageHistoryRepository history;
    private final LinkedResourceGuard linkedResources;
    private final Clock clock;

    public JobApplicationService(JobApplicationRepository applications, StageHistoryRepository history,
            LinkedResourceGuard linkedResources, Clock clock) {
        this.applications = applications;
        this.history = history;
        this.linkedResources = linkedResources;
        this.clock = clock;
    }

    public JobApplicationResponse create(UUID userId, JobApplicationRequest request) {
        ApplicationDetails details = validated(userId, request.toDetails());
        Stage initialStage = request.stage() == null ? Stage.WISHLIST : request.stage();
        Instant now = clock.instant();
        JobApplication application = applications.save(
                JobApplication.create(userId, details, initialStage, now, LocalDate.now(clock)));
        history.save(application.initialHistory(now));
        return JobApplicationResponse.from(application);
    }

    @Transactional(readOnly = true)
    public JobApplicationResponse get(UUID userId, UUID id) {
        return JobApplicationResponse.from(load(userId, id));
    }

    @Transactional(readOnly = true)
    public PageResponse<JobApplicationResponse> search(UUID userId, Stage stage, ApplicationSource source,
            String query, Pageable pageable) {
        return PageResponse.from(applications
                .findAll(JobApplicationRepository.search(userId, stage, source, query), pageable)
                .map(JobApplicationResponse::from));
    }

    /** All applications grouped into one column per stage, in pipeline order (empty columns included). */
    @Transactional(readOnly = true)
    public List<BoardColumn> board(UUID userId) {
        Map<Stage, List<JobApplicationResponse>> byStage = applications
                .findAllByUserIdOrderByStageChangedAtDesc(userId).stream()
                .map(JobApplicationResponse::from)
                .collect(Collectors.groupingBy(JobApplicationResponse::stage));
        return Arrays.stream(Stage.values())
                .map(stage -> new BoardColumn(stage, byStage.getOrDefault(stage, List.of())))
                .toList();
    }

    public JobApplicationResponse update(UUID userId, UUID id, JobApplicationRequest request) {
        if (request.version() == null) {
            throw new BadRequestException("VERSION_REQUIRED", "version is required when updating an application");
        }
        JobApplication application = load(userId, id);
        if (application.getVersion() != request.version()) {
            throw new ConflictException("CONCURRENT_MODIFICATION",
                    "The application was modified by another request. Reload and try again.");
        }
        application.updateDetails(validated(userId, request.toDetails()));
        applications.flush(); // surface version conflicts / constraint errors here, and return the new version
        return JobApplicationResponse.from(application);
    }

    public void delete(UUID userId, UUID id) {
        applications.delete(load(userId, id)); // stage_history rows go with it (ON DELETE CASCADE)
    }

    public JobApplicationResponse changeStage(UUID userId, UUID id, ChangeStageRequest request) {
        JobApplication application = load(userId, id);
        StageHistory entry = application.moveTo(request.stage(), request.note(), clock.instant(), LocalDate.now(clock));
        history.save(entry);
        applications.flush();
        return JobApplicationResponse.from(application);
    }

    @Transactional(readOnly = true)
    public List<StageHistoryResponse> history(UUID userId, UUID id) {
        load(userId, id);
        return history.findAllByApplicationIdOrderByChangedAtAsc(id).stream()
                .map(StageHistoryResponse::from)
                .toList();
    }

    // ---- Public API for other modules ----

    @Transactional(readOnly = true)
    public ApplicationSnapshot getSnapshot(UUID userId, UUID applicationId) {
        return ApplicationSnapshot.from(load(userId, applicationId));
    }

    public void linkResumeVersion(UUID userId, UUID applicationId, UUID resumeVersionId) {
        load(userId, applicationId).linkResumeVersion(resumeVersionId);
    }

    public void linkJobDescription(UUID userId, UUID applicationId, UUID jobDescriptionId) {
        linkedResources.assertJobDescriptionOwned(userId, jobDescriptionId);
        load(userId, applicationId).linkJobDescription(jobDescriptionId);
    }

    /** Applications sitting in APPLIED since before {@code cutoff}: candidates for a follow-up nudge. */
    @Transactional(readOnly = true)
    public List<ApplicationSnapshot> findAwaitingResponse(Instant cutoff) {
        return applications.findAllByStageAndStageChangedAtBefore(Stage.APPLIED, cutoff).stream()
                .map(ApplicationSnapshot::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ApplicationSnapshot> findAwaitingResponse(UUID userId, Instant cutoff) {
        return applications.findAllByUserIdAndStageAndStageChangedAtBefore(userId, Stage.APPLIED, cutoff).stream()
                .map(ApplicationSnapshot::from)
                .toList();
    }

    private JobApplication load(UUID userId, UUID id) {
        return applications.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Application", id));
    }

    private ApplicationDetails validated(UUID userId, ApplicationDetails details) {
        if (details.salaryMin() != null && details.salaryMax() != null && details.salaryMin() > details.salaryMax()) {
            throw new BadRequestException("INVALID_SALARY_RANGE", "salaryMin must not be greater than salaryMax");
        }
        if (details.jobDescriptionId() != null) {
            linkedResources.assertJobDescriptionOwned(userId, details.jobDescriptionId());
        }
        if (details.resumeVersionId() != null) {
            linkedResources.assertResumeVersionOwned(userId, details.resumeVersionId());
        }
        return details;
    }
}
