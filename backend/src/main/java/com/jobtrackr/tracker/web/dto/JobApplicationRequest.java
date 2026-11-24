package com.jobtrackr.tracker.web.dto;

import com.jobtrackr.tracker.domain.ApplicationDetails;
import com.jobtrackr.tracker.domain.ApplicationSource;
import com.jobtrackr.tracker.domain.Stage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.validator.constraints.URL;

/**
 * Body for create (POST) and full update (PUT). On update, {@code version} must echo the version the client
 * last read; a mismatch means someone else changed the application in between (HTTP-level optimistic locking).
 * {@code stage} is only used on create; afterwards stages change via the /stage endpoint.
 */
public record JobApplicationRequest(
        @NotBlank @Size(max = 200) String company,
        @NotBlank @Size(max = 200) String role,
        @URL @Size(max = 2048) String jobUrl,
        @Size(max = 200) String location,
        @NotNull ApplicationSource source,
        Stage stage,
        @PositiveOrZero Long salaryMin,
        @PositiveOrZero Long salaryMax,
        @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO currency code") String salaryCurrency,
        @Size(max = 200) String referralContact,
        LocalDate appliedOn,
        @Size(max = 10_000) String notes,
        UUID jobDescriptionId,
        UUID resumeVersionId,
        Long version) {

    public ApplicationDetails toDetails() {
        return new ApplicationDetails(company, role, jobUrl, location, source, salaryMin, salaryMax,
                salaryCurrency, referralContact, appliedOn, notes, jobDescriptionId, resumeVersionId);
    }
}
