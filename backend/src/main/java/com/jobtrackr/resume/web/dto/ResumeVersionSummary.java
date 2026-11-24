package com.jobtrackr.resume.web.dto;

import com.jobtrackr.resume.domain.ResumeVersion;
import com.jobtrackr.resume.domain.VersionStatus;
import java.time.Instant;
import java.util.UUID;

public record ResumeVersionSummary(UUID id, UUID resumeId, int versionNumber, String label, UUID parentVersionId,
        VersionStatus status, Instant createdAt) {

    public static ResumeVersionSummary from(ResumeVersion v) {
        return new ResumeVersionSummary(v.getId(), v.getResumeId(), v.getVersionNumber(), v.getLabel(),
                v.getParentVersionId(), v.getStatus(), v.getCreatedAt());
    }
}
