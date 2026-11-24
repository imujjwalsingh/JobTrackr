package com.jobtrackr.tracker.domain;

import java.time.LocalDate;
import java.util.UUID;

/** The user-editable fields of an application (everything except stage, which only changes via transitions). */
public record ApplicationDetails(
        String company,
        String role,
        String jobUrl,
        String location,
        ApplicationSource source,
        Long salaryMin,
        Long salaryMax,
        String salaryCurrency,
        String referralContact,
        LocalDate appliedOn,
        String notes,
        UUID jobDescriptionId,
        UUID resumeVersionId) {
}
