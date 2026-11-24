package com.jobtrackr.tracker.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class StageTest {

    @Test
    void definesTheExpectedPipeline() {
        assertThat(Stage.WISHLIST.allowedNext()).containsExactly(Stage.APPLIED);
        assertThat(Stage.APPLIED.allowedNext()).containsExactlyInAnyOrder(
                Stage.ASSESSMENT, Stage.INTERVIEWING, Stage.OFFER, Stage.REJECTED, Stage.GHOSTED);
        assertThat(Stage.ASSESSMENT.allowedNext()).containsExactlyInAnyOrder(
                Stage.INTERVIEWING, Stage.REJECTED, Stage.GHOSTED);
        assertThat(Stage.INTERVIEWING.allowedNext()).containsExactlyInAnyOrder(
                Stage.OFFER, Stage.REJECTED, Stage.GHOSTED);
        assertThat(Stage.GHOSTED.allowedNext()).containsExactlyInAnyOrder(
                Stage.ASSESSMENT, Stage.INTERVIEWING, Stage.REJECTED);
    }

    @Test
    void offerAndRejectedAreTerminal() {
        assertThat(Stage.OFFER.isTerminal()).isTrue();
        assertThat(Stage.REJECTED.isTerminal()).isTrue();
        assertThat(Stage.GHOSTED.isTerminal()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(Stage.class)
    void noStageTransitionsToItselfOrBackToWishlist(Stage stage) {
        assertThat(stage.canMoveTo(stage)).isFalse();
        assertThat(stage.canMoveTo(Stage.WISHLIST)).isFalse();
    }

    @Test
    void allowedNextIsReadOnly() {
        Set<Stage> next = Stage.APPLIED.allowedNext();
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class, () -> next.add(Stage.WISHLIST));
    }
}
