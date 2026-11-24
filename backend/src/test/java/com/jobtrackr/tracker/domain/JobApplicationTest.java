package com.jobtrackr.tracker.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JobApplicationTest {

    private static final Instant NOW = Instant.parse("2026-11-20T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-11-20");

    @Test
    void wishlistApplicationHasNoAppliedDate() {
        JobApplication application = JobApplication.create(UUID.randomUUID(), details(null), Stage.WISHLIST, NOW, TODAY);

        assertThat(application.getStage()).isEqualTo(Stage.WISHLIST);
        assertThat(application.getAppliedOn()).isNull();
        assertThat(application.getStageChangedAt()).isEqualTo(NOW);
    }

    @Test
    void creatingDirectlyInAppliedDefaultsAppliedDateToToday() {
        JobApplication application = JobApplication.create(UUID.randomUUID(), details(null), Stage.APPLIED, NOW, TODAY);

        assertThat(application.getAppliedOn()).isEqualTo(TODAY);
    }

    @Test
    void movingToAppliedRecordsHistoryAndAppliedDate() {
        JobApplication application = JobApplication.create(UUID.randomUUID(), details(null), Stage.WISHLIST, NOW, TODAY);
        Instant later = NOW.plusSeconds(3600);

        StageHistory entry = application.moveTo(Stage.APPLIED, "Sent via careers page", later, TODAY);

        assertThat(application.getStage()).isEqualTo(Stage.APPLIED);
        assertThat(application.getStageChangedAt()).isEqualTo(later);
        assertThat(application.getAppliedOn()).isEqualTo(TODAY);
        assertThat(entry.getFromStage()).isEqualTo(Stage.WISHLIST);
        assertThat(entry.getToStage()).isEqualTo(Stage.APPLIED);
        assertThat(entry.getNote()).isEqualTo("Sent via careers page");
        assertThat(entry.getChangedAt()).isEqualTo(later);
    }

    @Test
    void explicitAppliedDateIsKept() {
        LocalDate lastWeek = TODAY.minusDays(7);
        JobApplication application = JobApplication.create(UUID.randomUUID(), details(lastWeek), Stage.WISHLIST, NOW, TODAY);

        application.moveTo(Stage.APPLIED, null, NOW, TODAY);

        assertThat(application.getAppliedOn()).isEqualTo(lastWeek);
    }

    @Test
    void illegalTransitionIsRejectedAndStateIsUnchanged() {
        JobApplication application = JobApplication.create(UUID.randomUUID(), details(null), Stage.WISHLIST, NOW, TODAY);

        assertThatThrownBy(() -> application.moveTo(Stage.OFFER, null, NOW, TODAY))
                .isInstanceOf(InvalidStageTransitionException.class)
                .hasMessageContaining("WISHLIST to OFFER");
        assertThat(application.getStage()).isEqualTo(Stage.WISHLIST);
    }

    @Test
    void terminalStageCannotBeLeft() {
        JobApplication application = JobApplication.create(UUID.randomUUID(), details(null), Stage.APPLIED, NOW, TODAY);
        application.moveTo(Stage.REJECTED, null, NOW, TODAY);

        assertThatThrownBy(() -> application.moveTo(Stage.INTERVIEWING, null, NOW, TODAY))
                .isInstanceOf(InvalidStageTransitionException.class)
                .hasMessageContaining("final stage");
    }

    private static ApplicationDetails details(LocalDate appliedOn) {
        return new ApplicationDetails("  Acme  ", "Backend Engineer", null, "Bengaluru", ApplicationSource.LINKEDIN,
                null, null, null, " ", appliedOn, null, null, null);
    }
}
