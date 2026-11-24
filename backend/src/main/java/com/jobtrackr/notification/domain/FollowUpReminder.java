package com.jobtrackr.notification.domain;

import com.jobtrackr.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "follow_up_reminders")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FollowUpReminder extends BaseEntity {

    @Column(name = "application_id", nullable = false, updatable = false)
    private UUID applicationId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** Which wait this reminder was about: moving the application to another stage starts a new wait. */
    @Column(name = "stage_changed_at", nullable = false, updatable = false)
    private Instant stageChangedAt;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    public FollowUpReminder(UUID applicationId, UUID userId, Instant stageChangedAt, Instant sentAt) {
        this.applicationId = applicationId;
        this.userId = userId;
        this.stageChangedAt = stageChangedAt;
        this.sentAt = sentAt;
    }
}
