package com.jobtrackr.resume.web.dto;

import com.jobtrackr.resume.domain.ChunkKind;
import com.jobtrackr.resume.domain.ResumeChunk;
import com.jobtrackr.resume.domain.ResumeSection;
import com.jobtrackr.resume.domain.ResumeVersion;
import com.jobtrackr.resume.domain.VersionStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ResumeVersionResponse(UUID id, UUID resumeId, int versionNumber, String label, UUID parentVersionId,
        VersionStatus status, String failureReason, Instant createdAt, List<ChunkResponse> chunks) {

    public static ResumeVersionResponse from(ResumeVersion v, List<ResumeChunk> chunks) {
        return new ResumeVersionResponse(v.getId(), v.getResumeId(), v.getVersionNumber(), v.getLabel(),
                v.getParentVersionId(), v.getStatus(), v.getFailureReason(), v.getCreatedAt(),
                chunks.stream().map(ChunkResponse::from).toList());
    }

    public record ChunkResponse(UUID id, int position, ResumeSection section, ChunkKind kind, String text) {

        static ChunkResponse from(ResumeChunk c) {
            return new ChunkResponse(c.getId(), c.getPosition(), c.getSection(), c.getKind(), c.getText());
        }
    }
}
