package com.keerat.jobqueue.domain;

public enum JobStatus {
    PENDING,      // Ready to be picked up by a worker
    BLOCKED,      // Waiting for parent job(s) to complete (dependency)
    RUNNING,      // Currently being processed by a worker
    COMPLETED,    // Successfully finished
    FAILED,       // Failed, scheduled for retry
    DEAD_LETTER   // Exceeded max retries, moved to DLQ
}
