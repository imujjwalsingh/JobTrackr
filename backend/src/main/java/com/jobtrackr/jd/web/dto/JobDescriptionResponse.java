package com.jobtrackr.jd.web.dto;

import com.jobtrackr.jd.domain.JdStatus;
import com.jobtrackr.jd.domain.JobDescription;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record JobDescriptionResponse(
        UUID id,
        JdStatus status,
        String failureReason,
        String sourceUrl,
        String roleTitle,
        String company,
        String location,
        Integer minYearsExperience,
        String extractedBy,
        String rawText,
        List<RequirementResponse> requirements,
        Instant createdAt,
        Instant processedAt) {

    public static JobDescriptionResponse from(JobDescription jd, List<RequirementResponse> requirements) {
        return new JobDescriptionResponse(jd.getId(), jd.getStatus(), jd.getFailureReason(), jd.getSourceUrl(),
                jd.getRoleTitle(), jd.getCompany(), jd.getLocation(), jd.getMinYearsExperience(),
                jd.getExtractedBy(), jd.getRawText(), requirements, jd.getCreatedAt(), jd.getProcessedAt());
    }
}
