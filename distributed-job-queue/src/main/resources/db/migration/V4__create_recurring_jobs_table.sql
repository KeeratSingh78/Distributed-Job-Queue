-- Create recurring_jobs table for scheduled jobs
CREATE TABLE recurring_jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL UNIQUE,
    type VARCHAR(100) NOT NULL,
    payload JSONB,
    cron_expression VARCHAR(100) NOT NULL,
    priority INT NOT NULL DEFAULT 5,
    max_attempts INT NOT NULL DEFAULT 3,
    enabled BOOLEAN NOT NULL DEFAULT true,
    last_run_at TIMESTAMP,
    next_run_at TIMESTAMP,
    timezone VARCHAR(50) NOT NULL DEFAULT 'UTC',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- Index for finding jobs that need to be scheduled
CREATE INDEX idx_recurring_jobs_next_run ON recurring_jobs(next_run_at) WHERE enabled = true;

-- Index for job name lookups
CREATE INDEX idx_recurring_jobs_name ON recurring_jobs(name);

-- Add parent_job_id to jobs table for job dependencies
ALTER TABLE jobs ADD COLUMN parent_job_id UUID;
ALTER TABLE jobs ADD CONSTRAINT fk_parent_job FOREIGN KEY (parent_job_id) REFERENCES jobs(id) ON DELETE SET NULL;

-- Index for finding child jobs
CREATE INDEX idx_jobs_parent_id ON jobs(parent_job_id);

-- Add recurring_job_id to link jobs to their recurring schedule
ALTER TABLE jobs ADD COLUMN recurring_job_id UUID;
ALTER TABLE jobs ADD CONSTRAINT fk_recurring_job FOREIGN KEY (recurring_job_id) REFERENCES recurring_jobs(id) ON DELETE SET NULL;

-- Add rate limiting fields to jobs table
ALTER TABLE jobs ADD COLUMN rate_limit_key VARCHAR(200);
CREATE INDEX idx_jobs_rate_limit ON jobs(type, rate_limit_key, created_at);
