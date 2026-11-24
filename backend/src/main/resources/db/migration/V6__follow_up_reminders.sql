-- V6: follow-up reminders already sent.
-- One row per (application, stage entry): the unique key makes the reminder job idempotent, so a crash
-- after sending, or two instances racing, can never email the same nudge twice for the same wait.

CREATE TABLE follow_up_reminders (
    id               UUID PRIMARY KEY,
    application_id   UUID        NOT NULL REFERENCES job_applications (id) ON DELETE CASCADE,
    user_id          UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    stage_changed_at TIMESTAMPTZ NOT NULL,
    sent_at          TIMESTAMPTZ NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_follow_up_reminders UNIQUE (application_id, stage_changed_at)
);
CREATE INDEX idx_follow_up_reminders_user ON follow_up_reminders (user_id);
