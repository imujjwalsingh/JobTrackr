package com.jobtrackr.matcher.web.dto;

import com.jobtrackr.matcher.domain.RewriteSuggestion;
import com.jobtrackr.matcher.domain.SuggestionStatus;
import java.time.Instant;
import java.util.UUID;

public record SuggestionResponse(UUID id, UUID chunkId, String originalText, String suggestedText, String reason,
        String targetRequirements, SuggestionStatus status, String guardReason, Instant decidedAt) {

    public static SuggestionResponse from(RewriteSuggestion s) {
        return new SuggestionResponse(s.getId(), s.getChunkId(), s.getOriginalText(), s.getSuggestedText(),
                s.getReason(), s.getTargetRequirements(), s.getStatus(), s.getGuardReason(), s.getDecidedAt());
    }
}
