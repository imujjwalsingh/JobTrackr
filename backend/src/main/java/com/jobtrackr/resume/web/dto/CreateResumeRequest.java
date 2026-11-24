package com.jobtrackr.resume.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** JSON alternative to the multipart upload, for pasting LaTeX source directly. */
public record CreateResumeRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 200_000) String content) {
}
