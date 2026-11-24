-- V5: match reports (resume version vs job description) and bullet rewrite suggestions.

CREATE TABLE match_reports (
    id                  UUID PRIMARY KEY,
    user_id             UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    job_description_id  UUID        NOT NULL REFERENCES job_descriptions (id) ON DELETE CASCADE,
    resume_version_id   UUID        NOT NULL REFERENCES resume_versions (id) ON DELETE CASCADE,
    application_id      UUID        REFERENCES job_applications (id) ON DELETE SET NULL,
    status              VARCHAR(16) NOT NULL,
    overall_score       INT,
    skills_score        INT,
    experience_score    INT,
    keyword_score       INT,
    -- Immutable per-requirement breakdown; always read as a whole, so a JSON document fits better than tables.
    details_json        JSONB,
    rewrite_note        VARCHAR(500),
    failure_reason      VARCHAR(1000),
    tailored_version_id UUID        REFERENCES resume_versions (id) ON DELETE SET NULL,
    completed_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_match_reports_status CHECK (status IN ('PENDING', 'PROCESSING', 'DONE', 'FAILED'))
);
CREATE INDEX idx_match_reports_user ON match_reports (user_id, created_at DESC);
CREATE INDEX idx_match_reports_application ON match_reports (application_id);

CREATE TABLE rewrite_suggestions (
    id                  UUID PRIMARY KEY,
    match_report_id     UUID          NOT NULL REFERENCES match_reports (id) ON DELETE CASCADE,
    chunk_id            UUID          NOT NULL REFERENCES resume_chunks (id) ON DELETE CASCADE,
    original_text       VARCHAR(2000) NOT NULL,
    suggested_text      VARCHAR(2000) NOT NULL,
    reason              VARCHAR(1000),
    target_requirements VARCHAR(2000),
    status              VARCHAR(16)   NOT NULL,
    guard_reason        VARCHAR(500),
    decided_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_rewrite_suggestions_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'BLOCKED'))
);
CREATE INDEX idx_rewrite_suggestions_report ON rewrite_suggestions (match_report_id);
