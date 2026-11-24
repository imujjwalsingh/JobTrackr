package com.jobtrackr.resume.latex;

import com.jobtrackr.resume.domain.ChunkKind;
import com.jobtrackr.resume.domain.ResumeSection;

/** {@code start}/{@code end} delimit the chunk's editable text in the original source (end exclusive). */
public record ParsedChunk(ResumeSection section, ChunkKind kind, String text, int start, int end) {
}
