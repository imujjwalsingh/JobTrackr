package com.jobtrackr.jd.web.dto;

import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

/** Either a URL to fetch or the pasted text (pasting is more reliable: many job boards need JS or login). */
public record ImportJobDescriptionRequest(
        @URL(protocol = "") @Size(max = 2048) String url,
        @Size(max = 50_000) String text) {
}
