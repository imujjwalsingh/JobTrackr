package com.jobtrackr.matcher.web.dto;

import com.jobtrackr.matcher.domain.MatchReport;
import com.jobtrackr.matcher.domain.MatchStatus;
import java.time.Instant;
import java.util.UUID;

public record MatchReportSummary(UUID id, MatchStatus status, Integer overallScore, UUID jobDescriptionId,
        UUID resumeVersionId, UUID applicationId, UUID tailoredVersionId, Instant createdAt) {

    public static MatchReportSummary from(MatchReport r) {
        return new MatchReportSummary(r.getId(), r.getStatus(), r.getOverallScore(), r.getJobDescriptionId(),
                r.getResumeVersionId(), r.getApplicationId(), r.getTailoredVersionId(), r.getCreatedAt());
    }
}
