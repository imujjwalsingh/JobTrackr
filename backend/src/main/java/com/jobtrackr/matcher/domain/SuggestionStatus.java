package com.jobtrackr.matcher.domain;

public enum SuggestionStatus {
    /** Passed the guard; waiting for the user's decision. */
    PENDING,
    ACCEPTED,
    REJECTED,
    /** Rejected by the anti-hallucination guard; kept for transparency, never applied. */
    BLOCKED
}
