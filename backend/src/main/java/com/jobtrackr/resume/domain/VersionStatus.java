package com.jobtrackr.resume.domain;

public enum VersionStatus {
    /** Parsed; embeddings are being computed asynchronously. */
    PROCESSING,
    READY,
    FAILED
}
