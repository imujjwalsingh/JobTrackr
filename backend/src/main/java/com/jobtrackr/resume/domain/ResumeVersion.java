package com.jobtrackr.resume.domain;

import com.jobtrackr.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Immutable snapshot of resume content. Only the embedding status changes after creation. */
@Getter
@Entity
@Table(name = "resume_versions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResumeVersion extends BaseEntity {

    @Column(name = "resume_id", nullable = false, updatable = false)
    private UUID resumeId;

    @Column(name = "parent_version_id", updatable = false)
    private UUID parentVersionId;

    @Column(name = "version_number", nullable = false, updatable = false)
    private int versionNumber;

    @Column(nullable = false, length = 200, updatable = false)
    private String label;

    @Column(nullable = false, columnDefinition = "text", updatable = false)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private VersionStatus status;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    public ResumeVersion(UUID resumeId, UUID parentVersionId, int versionNumber, String label, String content) {
        this.resumeId = resumeId;
        this.parentVersionId = parentVersionId;
        this.versionNumber = versionNumber;
        this.label = label;
        this.content = content;
        this.status = VersionStatus.PROCESSING;
    }

    public void markReady() {
        this.status = VersionStatus.READY;
        this.failureReason = null;
    }

    public void markFailed(String reason) {
        this.status = VersionStatus.FAILED;
        this.failureReason = reason == null || reason.length() <= 1000 ? reason : reason.substring(0, 1000);
    }
}
