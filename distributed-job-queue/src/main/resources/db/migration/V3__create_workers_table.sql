-- Workers table for heartbeat and health tracking
CREATE TABLE workers (
    id              VARCHAR(100) PRIMARY KEY,
    last_heartbeat  TIMESTAMP DEFAULT NOW(),
    status          VARCHAR(20) DEFAULT 'ACTIVE',
    jobs_processed  INT DEFAULT 0,
    started_at      TIMESTAMP DEFAULT NOW()
);

-- Index for finding stale workers
CREATE INDEX idx_workers_heartbeat ON workers(last_heartbeat);
