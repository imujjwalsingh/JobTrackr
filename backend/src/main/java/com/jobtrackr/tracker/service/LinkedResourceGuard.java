package com.jobtrackr.tracker.service;

import com.jobtrackr.jd.service.JobDescriptionService;
import com.jobtrackr.resume.service.ResumeService;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Checks that ids an application points to (job description, resume version) belong to the same user,
 * by asking the owning modules through their public services.
 */
@Component
public class LinkedResourceGuard {

    private final JobDescriptionService jobDescriptions;
    private final ResumeService resumes;

    public LinkedResourceGuard(JobDescriptionService jobDescriptions, ResumeService resumes) {
        this.jobDescriptions = jobDescriptions;
        this.resumes = resumes;
    }

    public void assertJobDescriptionOwned(UUID userId, UUID jobDescriptionId) {
        jobDescriptions.assertOwned(userId, jobDescriptionId);
    }

    public void assertResumeVersionOwned(UUID userId, UUID resumeVersionId) {
        resumes.assertVersionOwned(userId, resumeVersionId);
    }
}
