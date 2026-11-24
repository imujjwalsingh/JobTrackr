-- V4: resumes, immutable versions and parsed chunks (with embeddings).

CREATE TABLE resumes (
    id            UUID PRIMARY KEY,
    user_id       UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name          VARCHAR(200) NOT NULL,
    source_format VARCHAR(16)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_resumes_source_format CHECK (source_format IN ('LATEX'))
);
CREATE INDEX idx_resumes_user ON resumes (user_id);

-- A version is never edited: tailoring a resume creates a child version (parent_version_id), so you can
-- always tell exactly which text was sent to which company.
CREATE TABLE resume_versions (
    id                UUID PRIMARY KEY,
    resume_id         UUID         NOT NULL REFERENCES resumes (id) ON DELETE CASCADE,
    parent_version_id UUID         REFERENCES resume_versions (id) ON DELETE SET NULL,
    version_number    INT          NOT NULL,
    label             VARCHAR(200) NOT NULL,
    content           TEXT         NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    failure_reason    VARCHAR(1000),
    created_at        TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uk_resume_versions_number UNIQUE (resume_id, version_number),
    CONSTRAINT ck_resume_versions_status CHECK (status IN ('PROCESSING', 'READY', 'FAILED'))
);

-- source_start/source_end: character span of the chunk's editable text inside the LaTeX source,
-- which lets an accepted rewrite be spliced back into the .tex without touching anything else.
CREATE TABLE resume_chunks (
    id                UUID PRIMARY KEY,
    resume_version_id UUID          NOT NULL REFERENCES resume_versions (id) ON DELETE CASCADE,
    position          INT           NOT NULL,
    section           VARCHAR(32)   NOT NULL,
    kind              VARCHAR(16)   NOT NULL,
    text              VARCHAR(2000) NOT NULL,
    source_start      INT           NOT NULL,
    source_end        INT           NOT NULL,
    embedding         vector(384),
    CONSTRAINT ck_resume_chunks_section CHECK (section IN
        ('SUMMARY', 'EXPERIENCE', 'PROJECTS', 'SKILLS', 'EDUCATION', 'CERTIFICATIONS', 'ACHIEVEMENTS', 'OTHER')),
    CONSTRAINT ck_resume_chunks_kind CHECK (kind IN ('BULLET', 'SKILLS', 'ENTRY', 'TEXT'))
);
CREATE INDEX idx_resume_chunks_version ON resume_chunks (resume_version_id, position);

ALTER TABLE job_applications
    ADD CONSTRAINT fk_job_applications_resume_version
        FOREIGN KEY (resume_version_id) REFERENCES resume_versions (id) ON DELETE SET NULL;
