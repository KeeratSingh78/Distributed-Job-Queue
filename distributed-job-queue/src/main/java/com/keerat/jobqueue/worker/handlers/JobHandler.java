package com.keerat.jobqueue.worker.handlers;

import com.keerat.jobqueue.domain.Job;

/**
 * Interface for job handlers
 * Each job type should have a corresponding handler implementation
 */
public interface JobHandler {
    
    /**
     * Get the job type this handler processes
     */
    String getJobType();
    
    /**
     * Handle/execute the job
     * @throws Exception if job processing fails
     */
    void handle(Job job) throws Exception;
}
