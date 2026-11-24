package com.jobtrackr.tracker.web.dto;

import com.jobtrackr.tracker.domain.Stage;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChangeStageRequest(@NotNull Stage stage, @Size(max = 1000) String note) {
}
