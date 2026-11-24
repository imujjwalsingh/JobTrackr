package com.jobtrackr.tracker.domain;

import com.jobtrackr.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Aggregate root of the tracker. Stage changes go through {@link #moveTo}, which enforces the state machine
 * and returns the history entry to persist, so a stage can't change without leaving an audit record.
 * Other modules' data (JD, resume version) is referenced by id only, never by JPA association.
 */
@Getter
@Entity
@Table(name = "job_applications")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class JobApplication extends AuditableEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 200)
    private String company;

    @Column(nullable = false, length = 200)
    private String role;

    @Column(name = "job_url", length = 2048)
    private String jobUrl;

    @Column(length = 200)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ApplicationSource source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Stage stage;

    @Column(name = "salary_min")
    private Long salaryMin;

    @Column(name = "salary_max")
    private Long salaryMax;

    @Column(name = "salary_currency", length = 3)
    private String salaryCurrency;

    @Column(name = "referral_contact", length = 200)
    private String referralContact;

    @Column(name = "applied_on")
    private LocalDate appliedOn;

    @Column(columnDefinition = "text")
    private String notes;

    @Column(name = "job_description_id")
    private UUID jobDescriptionId;

    @Column(name = "resume_version_id")
    private UUID resumeVersionId;

    @Column(name = "stage_changed_at", nullable = false)
    private Instant stageChangedAt;

    /** Optimistic lock: concurrent updates of the same card fail fast instead of overwriting each other. */
    @Version
    private long version;

    private JobApplication(UUID userId, ApplicationDetails details, Stage stage, Instant now) {
        this.userId = userId;
        this.stage = stage;
        this.stageChangedAt = now;
        apply(details);
    }

    public static JobApplication create(UUID userId, ApplicationDetails details, Stage initialStage,
            Instant now, LocalDate today) {
        JobApplication application = new JobApplication(userId, details, initialStage, now);
        if (initialStage != Stage.WISHLIST && application.appliedOn == null) {
            application.appliedOn = today;
        }
        return application;
    }

    /** History row for the creation itself (from = null). Call after the entity has an id. */
    public StageHistory initialHistory(Instant now) {
        return new StageHistory(getId(), null, stage, "Created", now);
    }

    public void updateDetails(ApplicationDetails details) {
        apply(details);
    }

    public StageHistory moveTo(Stage target, String note, Instant now, LocalDate today) {
        if (!stage.canMoveTo(target)) {
            throw new InvalidStageTransitionException(stage, target);
        }
        Stage from = stage;
        stage = target;
        stageChangedAt = now;
        if (target == Stage.APPLIED && appliedOn == null) {
            appliedOn = today;
        }
        return new StageHistory(getId(), from, target, note, now);
    }

    public void linkResumeVersion(UUID resumeVersionId) {
        this.resumeVersionId = resumeVersionId;
    }

    public void linkJobDescription(UUID jobDescriptionId) {
        this.jobDescriptionId = jobDescriptionId;
    }

    private void apply(ApplicationDetails details) {
        this.company = details.company().strip();
        this.role = details.role().strip();
        this.jobUrl = blankToNull(details.jobUrl());
        this.location = blankToNull(details.location());
        this.source = details.source();
        this.salaryMin = details.salaryMin();
        this.salaryMax = details.salaryMax();
        this.salaryCurrency = details.salaryCurrency();
        this.referralContact = blankToNull(details.referralContact());
        if (details.appliedOn() != null) {
            this.appliedOn = details.appliedOn();
        }
        this.notes = blankToNull(details.notes());
        this.jobDescriptionId = details.jobDescriptionId();
        this.resumeVersionId = details.resumeVersionId();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
