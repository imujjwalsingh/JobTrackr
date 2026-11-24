package com.jobtrackr.tracker.web.dto;

import com.jobtrackr.tracker.domain.ApplicationSource;
import com.jobtrackr.tracker.domain.JobApplication;
import com.jobtrackr.tracker.domain.Stage;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** {@code allowedNextStages} lets the UI enable only legal drop targets without duplicating the state machine. */
public record JobApplicationResponse(
        UUID id,
        String company,
        String role,
        String jobUrl,
        String location,
        ApplicationSource source,
        Stage stage,
        Set<Stage> allowedNextStages,
        Long salaryMin,
        Long salaryMax,
        String salaryCurrency,
        String referralContact,
        LocalDate appliedOn,
        String notes,
        UUID jobDescriptionId,
        UUID resumeVersionId,
        Instant stageChangedAt,
        long version,
        Instant createdAt,
        Instant updatedAt) {

    public static JobApplicationResponse from(JobApplication a) {
        return new JobApplicationResponse(a.getId(), a.getCompany(), a.getRole(), a.getJobUrl(), a.getLocation(),
                a.getSource(), a.getStage(), a.getStage().allowedNext(), a.getSalaryMin(), a.getSalaryMax(),
                a.getSalaryCurrency(), a.getReferralContact(), a.getAppliedOn(), a.getNotes(),
                a.getJobDescriptionId(), a.getResumeVersionId(), a.getStageChangedAt(), a.getVersion(),
                a.getCreatedAt(), a.getUpdatedAt());
    }
}
