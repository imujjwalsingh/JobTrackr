package com.jobtrackr.tracker.service;

import com.jobtrackr.tracker.domain.JobApplication;
import com.jobtrackr.tracker.domain.Stage;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Read-only view of an application handed to other modules (they never see the JPA entity). */
public record ApplicationSnapshot(
        UUID id,
        UUID userId,
        String company,
        String role,
        Stage stage,
        LocalDate appliedOn,
        Instant stageChangedAt,
        UUID jobDescriptionId,
        UUID resumeVersionId) {

    static ApplicationSnapshot from(JobApplication a) {
        return new ApplicationSnapshot(a.getId(), a.getUserId(), a.getCompany(), a.getRole(), a.getStage(),
                a.getAppliedOn(), a.getStageChangedAt(), a.getJobDescriptionId(), a.getResumeVersionId());
    }
}
