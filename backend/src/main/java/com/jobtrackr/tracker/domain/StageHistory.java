package com.jobtrackr.tracker.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

/** Append-only audit trail of stage changes; it feeds the timeline UI and the funnel analytics. */
@Getter
@Entity
@Table(name = "stage_history")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StageHistory {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "application_id", nullable = false, updatable = false)
    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_stage", updatable = false)
    private Stage fromStage;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_stage", nullable = false, updatable = false)
    private Stage toStage;

    @Column(length = 1000, updatable = false)
    private String note;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    StageHistory(UUID applicationId, Stage fromStage, Stage toStage, String note, Instant changedAt) {
        this.applicationId = applicationId;
        this.fromStage = fromStage;
        this.toStage = toStage;
        this.note = note;
        this.changedAt = changedAt;
    }
}
