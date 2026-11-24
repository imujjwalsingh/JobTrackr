package com.jobtrackr.tracker.domain;

import com.jobtrackr.common.error.ConflictException;

public class InvalidStageTransitionException extends ConflictException {

    public InvalidStageTransitionException(Stage from, Stage to) {
        super("INVALID_STAGE_TRANSITION", "Cannot move an application from " + from + " to " + to
                + (from.isTerminal() ? " (" + from + " is a final stage)" : "; allowed: " + from.allowedNext()));
    }
}
