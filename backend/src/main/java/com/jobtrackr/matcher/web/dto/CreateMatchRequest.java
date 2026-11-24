package com.jobtrackr.matcher.web.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** {@code applicationId} is optional; when given, the tailored resume version gets linked to that application. */
public record CreateMatchRequest(@NotNull UUID jobDescriptionId, @NotNull UUID resumeVersionId, UUID applicationId) {
}
