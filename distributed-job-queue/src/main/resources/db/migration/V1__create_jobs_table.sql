-- Jobs table - core of the system
CREATE TABLE jobs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    type            VARCHAR(100) NOT NULL,
    payload         JSONB,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    priority        INT DEFAULT 5,
    attempt_count   INT DEFAULT 0,
    max_attempts    INT DEFAULT 3,
    next_retry_at   TIMESTAMP,
    run_at          TIMESTAMP DEFAULT NOW(),
    worker_id       VARCHAR(100),
    failure_reason  TEXT,
    created_at      TIMESTAMP DEFAULT NOW(),
    updated_at      TIMESTAMP DEFAULT NOW()
);

-- Critical: partial index on PENDING jobs only for fast pickup query
CREATE INDEX idx_jobs_pending
    ON jobs(priority DESC, created_at ASC)
    WHERE status = 'PENDING';

-- For retry sweeper
CREATE INDEX idx_jobs_retry
    ON jobs(next_retry_at)
    WHERE status = 'FAILED';

-- For status queries
CREATE INDEX idx_jobs_status ON jobs(status);

-- For worker tracking
CREATE INDEX idx_jobs_worker ON jobs(worker_id) WHERE worker_id IS NOT NULL;
