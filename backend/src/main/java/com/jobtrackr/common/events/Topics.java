package com.jobtrackr.common.events;

/** Kafka topic names. Messages are keyed by aggregate id, so all events for one entity stay in order. */
public final class Topics {

    public static final String JD_IMPORTED = "jobtrackr.jd.imported";
    public static final String RESUME_VERSION_CREATED = "jobtrackr.resume.version-created";
    public static final String MATCH_REQUESTED = "jobtrackr.match.requested";

    private Topics() {
    }
}
