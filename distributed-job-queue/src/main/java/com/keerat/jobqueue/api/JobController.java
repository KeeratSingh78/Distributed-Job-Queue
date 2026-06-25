package com.keerat.jobqueue.api;

import com.keerat.jobqueue.api.dto.CreateJobRequest;
import com.keerat.jobqueue.api.dto.JobResponse;
import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.exception.RateLimitExceededException;
import com.keerat.jobqueue.service.JobDependencyService;
import com.keerat.jobqueue.service.JobService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
public class JobController {

    private final JobService jobService;
    private final JobDependencyService jobDependencyService;

    /**
     * Create a new job.
     * POST /api/jobs
     *
     * Phase 3: Optionally include parentJobId in the request body to create a dependent child job.
     * Returns 429 if the job type's rate limit is exceeded.
     */
    @PostMapping
    public ResponseEntity<?> createJob(@Valid @RequestBody CreateJobRequest request) {
        try {
            Job job = jobService.createJob(request);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(JobResponse.fromJob(job));
        } catch (RateLimitExceededException e) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of(
                        "error", "Rate limit exceeded",
                        "jobType", e.getJobType(),
                        "limit", e.getLimit(),
                        "windowSeconds", e.getWindowSeconds(),
                        "message", e.getMessage()
                    ));
        }
    }

    /**
     * Get job by ID.
     * GET /api/jobs/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> getJob(@PathVariable UUID id) {
        return jobService.getJobById(id)
                .map(job -> ResponseEntity.ok(JobResponse.fromJob(job)))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * List all jobs with optional status filter.
     * GET /api/jobs?status=PENDING&page=0&size=20
     */
    @GetMapping
    public ResponseEntity<Page<JobResponse>> listJobs(
            @RequestParam(required = false) JobStatus status,
            Pageable pageable) {

        Page<Job> jobs = status != null
                ? jobService.listJobsByStatus(status, pageable)
                : jobService.listJobs(pageable);

        return ResponseEntity.ok(jobs.map(JobResponse::fromJob));
    }

    /**
     * Cancel a pending job.
     * DELETE /api/jobs/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelJob(@PathVariable UUID id) {
        boolean cancelled = jobService.cancelJob(id);
        return cancelled
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    // =========================================================
    // Phase 3: Job Dependency Endpoints
    // =========================================================

    /**
     * Create a child job under a specific parent.
     * POST /api/jobs/{parentId}/children
     *
     * The child job is created with BLOCKED status and will automatically
     * transition to PENDING when the parent job completes.
     */
    @PostMapping("/{parentId}/children")
    public ResponseEntity<?> createChildJob(
            @PathVariable UUID parentId,
            @Valid @RequestBody CreateJobRequest request) {
        try {
            Job child = jobService.createChildJob(parentId, request);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(JobResponse.fromJob(child));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        } catch (RateLimitExceededException e) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of(
                        "error", "Rate limit exceeded",
                        "jobType", e.getJobType(),
                        "limit", e.getLimit(),
                        "windowSeconds", e.getWindowSeconds()
                    ));
        }
    }

    /**
     * List all child jobs of a given parent.
     * GET /api/jobs/{parentId}/children
     */
    @GetMapping("/{parentId}/children")
    public ResponseEntity<List<JobResponse>> getChildJobs(@PathVariable UUID parentId) {
        List<Job> children = jobDependencyService.getChildJobs(parentId);
        List<JobResponse> response = children.stream()
                .map(JobResponse::fromJob)
                .toList();
        return ResponseEntity.ok(response);
    }
}
