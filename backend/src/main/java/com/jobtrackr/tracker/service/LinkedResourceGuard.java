package com.jobtrackr.tracker.service;

import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Checks that ids an application points to (job description, resume version) belong to the same user,
 * by asking the owning modules through their public services.
 * The jd and resume modules plug in here as they are added.
 */
@Component
public class LinkedResourceGuard {

    public void assertJobDescriptionOwned(UUID userId, UUID jobDescriptionId) {
        // wired to the jd module in the JD import commit
    }

    public void assertResumeVersionOwned(UUID userId, UUID resumeVersionId) {
        // wired to the resume module in the resume upload commit
    }
}
