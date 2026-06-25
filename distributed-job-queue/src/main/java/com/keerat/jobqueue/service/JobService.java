package com.keerat.jobqueue.service;

import com.keerat.jobqueue.api.dto.CreateJobRequest;
import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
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
    private final RateLimitService rateLimitService;
    private final JobDependencyService jobDependencyService;

    /**
     * Create and enqueue a new job.
     *
     * Phase 3 additions:
     * - Rate limit check (throws RateLimitExceededException if exceeded)
     * - If parentJobId is set, validates parent and creates job as BLOCKED
     */
    @Transactional
    public Job createJob(CreateJobRequest request) {
        // Phase 3: Check rate limit before accepting job
        rateLimitService.checkRateLimit(request.getType());

        // Phase 3: Resolve dependency status
        JobStatus initialStatus = JobStatus.PENDING;
        UUID parentJobId = request.getParentJobId();

        if (parentJobId != null) {
            jobDependencyService.validateParent(parentJobId);
            initialStatus = JobStatus.BLOCKED;
            log.info("Creating child job with status BLOCKED, parent={}", parentJobId);
        }

        Job job = Job.builder()
                .type(request.getType())
                .payload(request.getPayload())
                .priority(request.getPriority() != null ? request.getPriority() : 5)
                .maxAttempts(request.getMaxAttempts() != null ? request.getMaxAttempts() : 3)
                .runAt(request.getRunAt() != null ? request.getRunAt() : LocalDateTime.now())
                .status(initialStatus)
                .attemptCount(0)
                .parentJobId(parentJobId)
                .build();

        Job savedJob = jobRepository.save(job);

        // Phase 4: Set MDC context for structured log tracing
        MDC.put("jobId", savedJob.getId().toString());
        MDC.put("jobType", savedJob.getType());

        // Increment metric
        Counter.builder("jobs.enqueued.total")
                .tag("type", savedJob.getType())
                .register(meterRegistry)
                .increment();

        log.info("Job created: id={}, type={}, priority={}, status={}",
                savedJob.getId(), savedJob.getType(), savedJob.getPriority(), savedJob.getStatus());

        // Phase 4: Clear MDC after logging
        MDC.remove("jobId");
        MDC.remove("jobType");

        return savedJob;
    }

    /**
     * Create a child job under a specific parent.
     * Always creates with BLOCKED status until the parent completes.
     */
    @Transactional
    public Job createChildJob(UUID parentJobId, CreateJobRequest request) {
        request.setParentJobId(parentJobId);
        return createJob(request);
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
