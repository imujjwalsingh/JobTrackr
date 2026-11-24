package com.jobtrackr.jd.web.dto;

import com.jobtrackr.jd.domain.JdStatus;
import com.jobtrackr.jd.domain.JobDescription;
import java.time.Instant;
import java.util.UUID;

public record JobDescriptionSummary(UUID id, JdStatus status, String roleTitle, String company, String sourceUrl,
        Instant createdAt) {

    public static JobDescriptionSummary from(JobDescription jd) {
        return new JobDescriptionSummary(jd.getId(), jd.getStatus(), jd.getRoleTitle(), jd.getCompany(),
                jd.getSourceUrl(), jd.getCreatedAt());
    }
}
