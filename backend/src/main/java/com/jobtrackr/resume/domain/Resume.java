package com.jobtrackr.resume.domain;

import com.jobtrackr.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A named resume ("Backend resume"); its content lives in immutable {@link ResumeVersion}s. */
@Getter
@Entity
@Table(name = "resumes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Resume extends AuditableEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_format", nullable = false, length = 16)
    private SourceFormat sourceFormat;

    public Resume(UUID userId, String name, SourceFormat sourceFormat) {
        this.userId = userId;
        this.name = name;
        this.sourceFormat = sourceFormat;
    }
}
