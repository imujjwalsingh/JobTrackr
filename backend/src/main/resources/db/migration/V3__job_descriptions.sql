-- V3: job descriptions and their (embedded) requirements.

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE job_descriptions (
    id                   UUID PRIMARY KEY,
    user_id              UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    source_url           VARCHAR(2048),
    raw_text             TEXT,
    status               VARCHAR(16)  NOT NULL,
    failure_reason       VARCHAR(1000),
    role_title           VARCHAR(200),
    company              VARCHAR(200),
    location             VARCHAR(200),
    min_years_experience INT,
    extraction_json      JSONB,
    extracted_by         VARCHAR(50),
    processed_at         TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL,
    updated_at           TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_job_descriptions_status CHECK (status IN ('PENDING', 'PROCESSING', 'READY', 'FAILED')),
    CONSTRAINT ck_job_descriptions_source CHECK (source_url IS NOT NULL OR raw_text IS NOT NULL)
);
CREATE INDEX idx_job_descriptions_user ON job_descriptions (user_id, created_at DESC);

-- One row per thing the JD asks for: a skill ("Kafka") or a responsibility sentence.
-- The embedding is written separately (JdbcTemplate) once computed; 384 dims = all-MiniLM-L6-v2.
CREATE TABLE jd_requirements (
    id                 UUID PRIMARY KEY,
    job_description_id UUID          NOT NULL REFERENCES job_descriptions (id) ON DELETE CASCADE,
    position           INT           NOT NULL,
    category           VARCHAR(16)   NOT NULL,
    priority           VARCHAR(16)   NOT NULL,
    text               VARCHAR(1000) NOT NULL,
    skill              VARCHAR(100),
    embedding          vector(384),
    CONSTRAINT ck_jd_requirements_category CHECK (category IN ('SKILL', 'RESPONSIBILITY')),
    CONSTRAINT ck_jd_requirements_priority CHECK (priority IN ('REQUIRED', 'NICE_TO_HAVE'))
);
CREATE INDEX idx_jd_requirements_jd ON jd_requirements (job_description_id, position);

ALTER TABLE job_applications
    ADD CONSTRAINT fk_job_applications_jd
        FOREIGN KEY (job_description_id) REFERENCES job_descriptions (id) ON DELETE SET NULL;
