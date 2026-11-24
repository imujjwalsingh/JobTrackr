package com.jobtrackr.resume.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

/** One bullet / skills line / entry heading of a version. The vector(384) embedding column is managed via SQL. */
@Getter
@Entity
@Table(name = "resume_chunks")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResumeChunk {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "resume_version_id", nullable = false, updatable = false)
    private UUID resumeVersionId;

    @Column(nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ResumeSection section;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ChunkKind kind;

    @Column(nullable = false, length = 2000)
    private String text;

    @Column(name = "source_start", nullable = false)
    private int sourceStart;

    @Column(name = "source_end", nullable = false)
    private int sourceEnd;

    public ResumeChunk(UUID resumeVersionId, int position, ResumeSection section, ChunkKind kind, String text,
            int sourceStart, int sourceEnd) {
        this.resumeVersionId = resumeVersionId;
        this.position = position;
        this.section = section;
        this.kind = kind;
        this.text = text;
        this.sourceStart = sourceStart;
        this.sourceEnd = sourceEnd;
    }
}
