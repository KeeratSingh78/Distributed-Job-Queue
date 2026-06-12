package com.keerat.jobqueue.service;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Random;

@Service
@RequiredArgsConstructor
@Slf4j
public class RetryService {
    
    private final JobRepository jobRepository;
    private final DeadLetterService deadLetterService;
    private final Random random = new Random();
    
    @Value("${retry.base-delay-ms:5000}")
    private long baseDelayMs;
    
    @Value("${retry.max-jitter-ms:1000}")
    private long maxJitterMs;
    
    /**
     * Handle job failure - schedule retry or move to DLQ
     */
    @Transactional
    public void handleJobFailure(Job job, String errorMessage) {
        job.setAttemptCount(job.getAttemptCount() + 1);
        job.setFailureReason(errorMessage);
        job.setUpdatedAt(LocalDateTime.now());
        
        if (job.getAttemptCount() >= job.getMaxAttempts()) {
            // Max attempts reached - move to dead letter queue
            log.warn("Job max attempts reached, moving to DLQ: id={}, type={}, attempts={}", 
                    job.getId(), job.getType(), job.getAttemptCount());
            
            deadLetterService.moveToDeadLetterQueue(job);
            job.setStatus(JobStatus.DEAD_LETTER);
        } else {
            // Schedule retry with exponential backoff + jitter
            long delayMs = calculateRetryDelay(job.getAttemptCount());
            LocalDateTime nextRetry = LocalDateTime.now().plusNanos(delayMs * 1_000_000);
            
            job.setStatus(JobStatus.FAILED);
            job.setNextRetryAt(nextRetry);
            job.setWorkerId(null); // Release worker assignment
            
            log.info("Job failed, scheduling retry: id={}, type={}, attempt={}/{}, nextRetry={}", 
                    job.getId(), job.getType(), job.getAttemptCount(), 
                    job.getMaxAttempts(), nextRetry);
        }
        
        jobRepository.save(job);
    }
    
    /**
     * Calculate retry delay with exponential backoff + jitter
     * Formula: baseDelay * (2 ^ attemptCount) + random jitter
     */
    private long calculateRetryDelay(int attemptCount) {
        long exponentialDelay = (long) (baseDelayMs * Math.pow(2, attemptCount - 1));
        long jitter = random.nextLong(maxJitterMs + 1);
        return exponentialDelay + jitter;
    }
    
    /**
     * Find and reset failed jobs that are ready for retry
     */
    @Transactional
    public void processRetries() {
        var jobsToRetry = jobRepository.findJobsReadyForRetry(LocalDateTime.now());
        
        for (Job job : jobsToRetry) {
            job.setStatus(JobStatus.PENDING);
            job.setNextRetryAt(null);
            job.setWorkerId(null);
            jobRepository.save(job);
            
            log.info("Job moved back to PENDING for retry: id={}, type={}, attempt={}", 
                    job.getId(), job.getType(), job.getAttemptCount());
        }
    }
}
