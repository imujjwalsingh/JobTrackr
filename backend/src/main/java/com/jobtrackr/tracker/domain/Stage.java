package com.jobtrackr.tracker.domain;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Pipeline stages and the allowed moves between them: a small state machine kept next to the data
 * it governs, so it is trivial to unit test exhaustively and impossible to bypass from a controller.
 */
public enum Stage {
    WISHLIST,
    APPLIED,
    ASSESSMENT,
    INTERVIEWING,
    OFFER,
    REJECTED,
    GHOSTED;

    private static final Map<Stage, Set<Stage>> TRANSITIONS = new EnumMap<>(Stage.class);

    static {
        TRANSITIONS.put(WISHLIST, EnumSet.of(APPLIED));
        TRANSITIONS.put(APPLIED, EnumSet.of(ASSESSMENT, INTERVIEWING, OFFER, REJECTED, GHOSTED));
        TRANSITIONS.put(ASSESSMENT, EnumSet.of(INTERVIEWING, REJECTED, GHOSTED));
        TRANSITIONS.put(INTERVIEWING, EnumSet.of(OFFER, REJECTED, GHOSTED));
        // Companies sometimes reply weeks later, so "ghosted" is not final.
        TRANSITIONS.put(GHOSTED, EnumSet.of(ASSESSMENT, INTERVIEWING, REJECTED));
        TRANSITIONS.put(OFFER, EnumSet.noneOf(Stage.class));
        TRANSITIONS.put(REJECTED, EnumSet.noneOf(Stage.class));
    }

    public Set<Stage> allowedNext() {
        return Collections.unmodifiableSet(TRANSITIONS.get(this));
    }

    public boolean canMoveTo(Stage target) {
        return TRANSITIONS.get(this).contains(target);
    }

    public boolean isTerminal() {
        return TRANSITIONS.get(this).isEmpty();
    }
}
