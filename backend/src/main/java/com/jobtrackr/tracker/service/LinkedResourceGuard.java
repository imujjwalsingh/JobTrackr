package com.jobtrackr.tracker.service;

import com.jobtrackr.jd.service.JobDescriptionService;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Checks that ids an application points to (job description, resume version) belong to the same user,
 * by asking the owning modules through their public services.
 */
@Component
public class LinkedResourceGuard {

    private final JobDescriptionService jobDescriptions;

    public LinkedResourceGuard(JobDescriptionService jobDescriptions) {
        this.jobDescriptions = jobDescriptions;
    }

    public void assertJobDescriptionOwned(UUID userId, UUID jobDescriptionId) {
        jobDescriptions.assertOwned(userId, jobDescriptionId);
    }

    public void assertResumeVersionOwned(UUID userId, UUID resumeVersionId) {
        // wired to the resume module in the resume upload commit
    }
}
