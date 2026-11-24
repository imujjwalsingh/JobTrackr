package com.jobtrackr.resume.web.dto;

import com.jobtrackr.resume.domain.Resume;
import com.jobtrackr.resume.domain.SourceFormat;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** {@code versions} are newest first. */
public record ResumeResponse(UUID id, String name, SourceFormat sourceFormat, Instant createdAt,
        List<ResumeVersionSummary> versions) {

    public static ResumeResponse from(Resume resume, List<ResumeVersionSummary> versions) {
        return new ResumeResponse(resume.getId(), resume.getName(), resume.getSourceFormat(), resume.getCreatedAt(),
                versions);
    }
}
