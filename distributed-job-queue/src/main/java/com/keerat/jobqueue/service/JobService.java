package com.keerat.jobqueue.service;

import com.keerat.jobqueue.api.dto.CreateJobRequest;
import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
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
public class JobService {
    
    private final JobRepository jobRepository;
    private final MeterRegistry meterRegistry;
    
    /**
     * Create and enqueue a new job
     */
    @Transactional
    public Job createJob(CreateJobRequest request) {
        Job job = Job.builder()
                .type(request.getType())
                .payload(request.getPayload())
                .priority(request.getPriority() != null ? request.getPriority() : 5)
                .maxAttempts(request.getMaxAttempts() != null ? request.getMaxAttempts() : 3)
                .runAt(request.getRunAt() != null ? request.getRunAt() : LocalDateTime.now())
                .status(JobStatus.PENDING)
                .attemptCount(0)
                .build();
        
        Job savedJob = jobRepository.save(job);
        
        // Increment metric
        Counter.builder("jobs.enqueued.total")
                .tag("type", savedJob.getType())
                .register(meterRegistry)
                .increment();
        
        log.info("Job created: id={}, type={}, priority={}", 
                savedJob.getId(), savedJob.getType(), savedJob.getPriority());
        
        return savedJob;
    }
    
    /**
     * Get job by ID
     */
    @Transactional(readOnly = true)
    public Optional<Job> getJobById(UUID id) {
        return jobRepository.findById(id);
    }
    
    /**
     * List all jobs with pagination
     */
    @Transactional(readOnly = true)
    public Page<Job> listJobs(Pageable pageable) {
        return jobRepository.findAll(pageable);
    }
    
    /**
     * List jobs by status
     */
    @Transactional(readOnly = true)
    public Page<Job> listJobsByStatus(JobStatus status, Pageable pageable) {
        return jobRepository.findByStatus(status, pageable);
    }
    
    /**
     * Cancel a pending job
     */
    @Transactional
    public boolean cancelJob(UUID id) {
        Optional<Job> jobOpt = jobRepository.findById(id);
        if (jobOpt.isPresent() && jobOpt.get().getStatus() == JobStatus.PENDING) {
            jobRepository.deleteById(id);
            log.info("Job cancelled: id={}", id);
            return true;
        }
        return false;
    }
    
    /**
     * Count jobs by status
     */
    @Transactional(readOnly = true)
    public long countJobsByStatus(JobStatus status) {
        return jobRepository.countByStatus(status);
    }
}
