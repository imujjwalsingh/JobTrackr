package com.jobtrackr.jd.domain;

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
@Table(name = "job_descriptions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class JobDescription extends AuditableEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "source_url", length = 2048)
    private String sourceUrl;

    @Column(name = "raw_text", columnDefinition = "text")
    private String rawText;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private JdStatus status;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "role_title", length = 200)
    private String roleTitle;

    @Column(length = 200)
    private String company;

    @Column(length = 200)
    private String location;

    @Column(name = "min_years_experience")
    private Integer minYearsExperience;

    /** The raw extraction as returned by the LLM, kept for transparency/debugging. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "extraction_json", columnDefinition = "jsonb")
    private String extractionJson;

    @Column(name = "extracted_by", length = 50)
    private String extractedBy;

    @Column(name = "processed_at")
    private Instant processedAt;

    public JobDescription(UUID userId, String sourceUrl, String rawText) {
        this.userId = userId;
        this.sourceUrl = sourceUrl;
        this.rawText = rawText;
        this.status = JdStatus.PENDING;
    }

    /** @return false if there is nothing to do (already finished): makes redelivered events harmless. */
    public boolean startProcessing() {
        if (status == JdStatus.READY || status == JdStatus.FAILED) {
            return false;
        }
        status = JdStatus.PROCESSING;
        return true;
    }

    public void complete(String analysedText, String roleTitle, String company, String location,
            Integer minYearsExperience, String extractionJson, String extractedBy, Instant now) {
        this.rawText = analysedText;
        this.roleTitle = truncate(roleTitle, 200);
        this.company = truncate(company, 200);
        this.location = truncate(location, 200);
        this.minYearsExperience = minYearsExperience;
        this.extractionJson = extractionJson;
        this.extractedBy = extractedBy;
        this.processedAt = now;
        this.failureReason = null;
        this.status = JdStatus.READY;
    }

    public void fail(String reason, Instant now) {
        this.failureReason = truncate(reason, 1000);
        this.processedAt = now;
        this.status = JdStatus.FAILED;
    }

    public void resetForRetry() {
        this.status = JdStatus.PENDING;
        this.failureReason = null;
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
