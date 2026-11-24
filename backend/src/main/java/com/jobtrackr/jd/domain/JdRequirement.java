package com.jobtrackr.jd.domain;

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

/**
 * The {@code embedding vector(384)} column is intentionally not mapped: vectors are written and compared
 * with plain SQL (see RequirementEmbeddingRepository), which keeps the pgvector usage explicit.
 */
@Getter
@Entity
@Table(name = "jd_requirements")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class JdRequirement {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "job_description_id", nullable = false, updatable = false)
    private UUID jobDescriptionId;

    @Column(nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RequirementCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RequirementPriority priority;

    @Column(nullable = false, length = 1000)
    private String text;

    /** Canonical skill name for SKILL requirements (used for keyword matching and insights). */
    @Column(length = 100)
    private String skill;

    public JdRequirement(UUID jobDescriptionId, int position, RequirementCategory category,
            RequirementPriority priority, String text, String skill) {
        this.jobDescriptionId = jobDescriptionId;
        this.position = position;
        this.category = category;
        this.priority = priority;
        this.text = text;
        this.skill = skill;
    }
}
