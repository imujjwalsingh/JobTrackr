package com.jobtrackr.tracker.web.dto;

import com.jobtrackr.tracker.domain.Stage;
import com.jobtrackr.tracker.domain.StageHistory;
import java.time.Instant;
import java.util.UUID;

public record StageHistoryResponse(UUID id, Stage fromStage, Stage toStage, String note, Instant changedAt) {

    public static StageHistoryResponse from(StageHistory h) {
        return new StageHistoryResponse(h.getId(), h.getFromStage(), h.getToStage(), h.getNote(), h.getChangedAt());
    }
}
