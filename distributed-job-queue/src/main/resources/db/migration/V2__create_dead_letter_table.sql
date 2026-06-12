-- Dead Letter Queue table for unrecoverable jobs
CREATE TABLE dead_letter_jobs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    original_job_id UUID NOT NULL,
    type            VARCHAR(100),
    payload         JSONB,
    failure_reason  TEXT,
    attempt_count   INT,
    failed_at       TIMESTAMP DEFAULT NOW()
);

-- Index for querying by type
CREATE INDEX idx_dlq_type ON dead_letter_jobs(type);

-- Index for time-based queries
CREATE INDEX idx_dlq_failed_at ON dead_letter_jobs(failed_at DESC);
