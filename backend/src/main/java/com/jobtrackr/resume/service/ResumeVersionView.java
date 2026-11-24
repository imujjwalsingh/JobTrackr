package com.jobtrackr.resume.service;

import java.util.List;
import java.util.UUID;

/** What other modules see of a resume version: plain types, no entities or resume enums. */
public record ResumeVersionView(UUID id, UUID resumeId, boolean ready, String label, List<ChunkView> chunks) {

    public record ChunkView(UUID id, String section, String text, boolean bullet, boolean skillsLine) {
    }
}
