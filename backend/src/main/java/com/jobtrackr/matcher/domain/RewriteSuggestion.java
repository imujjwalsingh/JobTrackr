package com.jobtrackr.matcher.domain;

import com.jobtrackr.common.error.ConflictException;
import com.jobtrackr.common.persistence.BaseEntity;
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

@Getter
@Entity
@Table(name = "rewrite_suggestions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewriteSuggestion extends BaseEntity {

    @Column(name = "match_report_id", nullable = false, updatable = false)
    private UUID matchReportId;

    @Column(name = "chunk_id", nullable = false, updatable = false)
    private UUID chunkId;

    @Column(name = "original_text", nullable = false, length = 2000)
    private String originalText;

    @Column(name = "suggested_text", nullable = false, length = 2000)
    private String suggestedText;

    @Column(length = 1000)
    private String reason;

    @Column(name = "target_requirements", length = 2000)
    private String targetRequirements;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SuggestionStatus status;

    @Column(name = "guard_reason", length = 500)
    private String guardReason;

    @Column(name = "decided_at")
    private Instant decidedAt;

    public RewriteSuggestion(UUID matchReportId, UUID chunkId, String originalText, String suggestedText,
            String reason, String targetRequirements, boolean allowedByGuard, String guardReason) {
        this.matchReportId = matchReportId;
        this.chunkId = chunkId;
        this.originalText = truncate(originalText, 2000);
        this.suggestedText = truncate(suggestedText, 2000);
        this.reason = truncate(reason, 1000);
        this.targetRequirements = truncate(targetRequirements, 2000);
        this.status = allowedByGuard ? SuggestionStatus.PENDING : SuggestionStatus.BLOCKED;
        this.guardReason = truncate(guardReason, 500);
    }

    public void decide(SuggestionStatus decision, Instant now) {
        if (status == SuggestionStatus.BLOCKED) {
            throw new ConflictException("SUGGESTION_BLOCKED",
                    "This suggestion was blocked by the hallucination guard and cannot be accepted");
        }
        if (decision != SuggestionStatus.ACCEPTED && decision != SuggestionStatus.REJECTED) {
            throw new ConflictException("INVALID_DECISION", "Decision must be ACCEPTED or REJECTED");
        }
        this.status = decision;
        this.decidedAt = now;
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
