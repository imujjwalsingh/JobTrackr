package com.jobtrackr.matcher.domain;

import com.jobtrackr.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Entity
@Table(name = "match_reports")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MatchReport extends AuditableEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "job_description_id", nullable = false, updatable = false)
    private UUID jobDescriptionId;

    @Column(name = "resume_version_id", nullable = false, updatable = false)
    private UUID resumeVersionId;

    @Column(name = "application_id")
    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private MatchStatus status;

    @Column(name = "overall_score")
    private Integer overallScore;

    @Column(name = "skills_score")
    private Integer skillsScore;

    @Column(name = "experience_score")
    private Integer experienceScore;

    @Column(name = "keyword_score")
    private Integer keywordScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details_json", columnDefinition = "jsonb")
    private String detailsJson;

    @Column(name = "rewrite_note", length = 500)
    private String rewriteNote;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "tailored_version_id")
    private UUID tailoredVersionId;

    @Column(name = "completed_at")
    private Instant completedAt;

    public MatchReport(UUID userId, UUID jobDescriptionId, UUID resumeVersionId, UUID applicationId) {
        this.userId = userId;
        this.jobDescriptionId = jobDescriptionId;
        this.resumeVersionId = resumeVersionId;
        this.applicationId = applicationId;
        this.status = MatchStatus.PENDING;
    }

    /** @return false if already finished, which makes redelivered events no-ops. */
    public boolean startProcessing() {
        if (status == MatchStatus.DONE || status == MatchStatus.FAILED) {
            return false;
        }
        status = MatchStatus.PROCESSING;
        return true;
    }

    public void complete(int overall, int skills, int experience, int keywords, String detailsJson,
            String rewriteNote, Instant now) {
        this.overallScore = overall;
        this.skillsScore = skills;
        this.experienceScore = experience;
        this.keywordScore = keywords;
        this.detailsJson = detailsJson;
        this.rewriteNote = rewriteNote;
        this.failureReason = null;
        this.completedAt = now;
        this.status = MatchStatus.DONE;
    }

    public void fail(String reason, Instant now) {
        this.failureReason = reason;
        this.completedAt = now;
        this.status = MatchStatus.FAILED;
    }

    public void recordTailoredVersion(UUID versionId) {
        this.tailoredVersionId = versionId;
    }
}
