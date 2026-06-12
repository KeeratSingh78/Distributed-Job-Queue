package com.keerat.jobqueue.api;

import com.keerat.jobqueue.api.dto.CreateJobRequest;
import com.keerat.jobqueue.api.dto.JobResponse;
import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.service.JobService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
public class JobController {
    
    private final JobService jobService;
    
    /**
     * Create a new job
     * POST /api/jobs
     */
    @PostMapping
    public ResponseEntity<JobResponse> createJob(@Valid @RequestBody CreateJobRequest request) {
        Job job = jobService.createJob(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(JobResponse.fromJob(job));
    }
    
    /**
     * Get job by ID
     * GET /api/jobs/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> getJob(@PathVariable UUID id) {
        return jobService.getJobById(id)
                .map(job -> ResponseEntity.ok(JobResponse.fromJob(job)))
                .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * List all jobs with optional status filter
     * GET /api/jobs?status=PENDING&page=0&size=20
     */
    @GetMapping
    public ResponseEntity<Page<JobResponse>> listJobs(
            @RequestParam(required = false) JobStatus status,
            Pageable pageable) {
        
        Page<Job> jobs = status != null 
                ? jobService.listJobsByStatus(status, pageable)
                : jobService.listJobs(pageable);
        
        Page<JobResponse> response = jobs.map(JobResponse::fromJob);
        return ResponseEntity.ok(response);
    }
    
    /**
     * Cancel a pending job
     * DELETE /api/jobs/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelJob(@PathVariable UUID id) {
        boolean cancelled = jobService.cancelJob(id);
        return cancelled 
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
