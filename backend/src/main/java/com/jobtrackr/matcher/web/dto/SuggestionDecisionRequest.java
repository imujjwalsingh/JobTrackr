package com.jobtrackr.matcher.web.dto;

import com.jobtrackr.matcher.domain.SuggestionStatus;
import jakarta.validation.constraints.NotNull;

public record SuggestionDecisionRequest(@NotNull SuggestionStatus decision) {
}
