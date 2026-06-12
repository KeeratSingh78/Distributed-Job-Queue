package com.keerat.jobqueue.service;

import com.keerat.jobqueue.domain.DeadLetterJob;
import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.DeadLetterJobRepository;
import com.keerat.jobqueue.repository.JobRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeadLetterService {
    
    private final DeadLetterJobRepository deadLetterJobRepository;
    private final JobRepository jobRepository;
    private final MeterRegistry meterRegistry;
    
    /**
     * Move a failed job to the dead letter queue
     */
    @Transactional
    public DeadLetterJob moveToDeadLetterQueue(Job job) {
        DeadLetterJob deadLetterJob = DeadLetterJob.builder()
                .originalJobId(job.getId())
                .type(job.getType())
                .payload(job.getPayload())
                .failureReason(job.getFailureReason())
                .attemptCount(job.getAttemptCount())
                .failedAt(LocalDateTime.now())
                .build();
        
        DeadLetterJob saved = deadLetterJobRepository.save(deadLetterJob);
        
        // Increment DLQ metric
        Counter.builder("jobs.dlq.total")
                .tag("type", job.getType())
                .register(meterRegistry)
                .increment();
        
        log.warn("Job moved to DLQ: jobId={}, dlqId={}, type={}, reason={}", 
                job.getId(), saved.getId(), job.getType(), job.getFailureReason());
        
        return saved;
    }
    
    /**
     * Get all dead letter jobs with pagination
     */
    @Transactional(readOnly = true)
    public Page<DeadLetterJob> listDeadLetterJobs(Pageable pageable) {
        return deadLetterJobRepository.findAll(pageable);
    }
    
    /**
     * Get dead letter jobs by type
     */
    @Transactional(readOnly = true)
    public Page<DeadLetterJob> listDeadLetterJobsByType(String type, Pageable pageable) {
        return deadLetterJobRepository.findByType(type, pageable);
    }
    
    /**
     * Replay a dead letter job - create a new job from DLQ entry
     */
    @Transactional
    public Job replayDeadLetterJob(UUID dlqId) {
        Optional<DeadLetterJob> dlqOpt = deadLetterJobRepository.findById(dlqId);
        
        if (dlqOpt.isEmpty()) {
            throw new IllegalArgumentException("Dead letter job not found: " + dlqId);
        }
        
        DeadLetterJob dlq = dlqOpt.get();
        
        // Create a new job with the same payload
        Job newJob = Job.builder()
                .type(dlq.getType())
                .payload(dlq.getPayload())
                .status(JobStatus.PENDING)
                .priority(5) // Default priority
                .attemptCount(0) // Reset attempt count
                .maxAttempts(3) // Default max attempts
                .runAt(LocalDateTime.now())
                .build();
        
        Job savedJob = jobRepository.save(newJob);
        
        log.info("Dead letter job replayed: dlqId={}, newJobId={}, type={}", 
                dlqId, savedJob.getId(), savedJob.getType());
        
        return savedJob;
    }
    
    /**
     * Permanently delete a dead letter job
     */
    @Transactional
    public boolean deleteDeadLetterJob(UUID dlqId) {
        if (deadLetterJobRepository.existsById(dlqId)) {
            deadLetterJobRepository.deleteById(dlqId);
            log.info("Dead letter job deleted: id={}", dlqId);
            return true;
        }
        return false;
    }
    
    /**
     * Get DLQ count
     */
    @Transactional(readOnly = true)
    public long getDeadLetterJobCount() {
        return deadLetterJobRepository.count();
    }
}
