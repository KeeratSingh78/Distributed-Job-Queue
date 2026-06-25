package com.keerat.jobqueue.worker;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.service.JobDependencyService;
import com.keerat.jobqueue.service.RetryService;
import com.keerat.jobqueue.worker.handlers.JobHandler;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
@ConditionalOnProperty(name = "worker.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class JobWorker {
    
    private final JobRepository jobRepository;
    private final RetryService retryService;
    private final JobDependencyService jobDependencyService;
    private final List<JobHandler> handlers;
    private final MeterRegistry meterRegistry;
    
    @Value("${worker.id}")
    private String workerId;
    
    @Value("${worker.thread-pool-size:5}")
    private int threadPoolSize;
    
    @Value("${worker.poll-interval-ms:500}")
    private long pollIntervalMs;
    
    private ExecutorService executorService;
    private volatile boolean running = false;
    private volatile boolean shutdownRequested = false;
    private Thread pollingThread;
    private Map<String, JobHandler> handlerMap;
    private int activeJobCount = 0;
    private final Object activeJobLock = new Object();
    
    @PostConstruct
    public void start() {
        // Phase 4: Set MDC context for worker identification in structured logs
        MDC.put("workerId", workerId);
        
        // Build handler map
        handlerMap = handlers.stream()
                .collect(Collectors.toMap(JobHandler::getJobType, h -> h));
        
        log.info("Registered job handlers: {}", handlerMap.keySet());
        
        // Initialize thread pool
        executorService = Executors.newFixedThreadPool(threadPoolSize);
        
        // Start polling thread
        running = true;
        pollingThread = new Thread(this::pollLoop, "JobWorker-" + workerId);
        pollingThread.start();
        
        log.info("JobWorker started: workerId={}, threadPoolSize={}, pollIntervalMs={}", 
                workerId, threadPoolSize, pollIntervalMs);
    }
    
    @PreDestroy
    public void shutdown() {
        log.info("Shutting down JobWorker: workerId={}", workerId);
        shutdownRequested = true;
        running = false;
        
        // Stop accepting new jobs
        if (pollingThread != null) {
            pollingThread.interrupt();
            try {
                pollingThread.join(5000); // Wait up to 5 seconds for polling thread
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        
        // Wait for active jobs to complete
        log.info("Waiting for {} active jobs to complete", activeJobCount);
        long waitStart = System.currentTimeMillis();
        long maxWaitMs = 30000; // 30 seconds max wait
        
        synchronized (activeJobLock) {
            while (activeJobCount > 0 && (System.currentTimeMillis() - waitStart) < maxWaitMs) {
                try {
                    activeJobLock.wait(1000);
                    log.info("Still waiting for {} active jobs...", activeJobCount);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        
        if (activeJobCount > 0) {
            log.warn("Forcing shutdown with {} jobs still active", activeJobCount);
        }
        
        // Shutdown executor
        if (executorService != null) {
            executorService.shutdown();
            try {
                if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                    log.warn("Executor did not terminate in time, forcing shutdown");
                    executorService.shutdownNow();
                    if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                        log.error("Executor did not terminate");
                    }
                }
            } catch (InterruptedException e) {
                executorService.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        
        // Mark any remaining RUNNING jobs from this worker as PENDING for recovery
        resetRunningJobs();
        
        log.info("JobWorker shutdown complete: workerId={}", workerId);
    }
    
    @Transactional
    protected void resetRunningJobs() {
        try {
            List<Job> runningJobs = jobRepository.findByStatusAndWorkerId(JobStatus.RUNNING, workerId);
            for (Job job : runningJobs) {
                log.warn("Resetting job to PENDING on shutdown: id={}, type={}", job.getId(), job.getType());
                job.setStatus(JobStatus.PENDING);
                job.setWorkerId(null);
                job.setUpdatedAt(LocalDateTime.now());
                jobRepository.save(job);
            }
            if (!runningJobs.isEmpty()) {
                log.info("Reset {} jobs to PENDING on graceful shutdown", runningJobs.size());
            }
        } catch (Exception e) {
            log.error("Error resetting running jobs on shutdown", e);
        }
    }
    
    private void pollLoop() {
        while (running && !shutdownRequested) {
            try {
                // Process retry queue first
                retryService.processRetries();
                
                // Check if we should stop accepting new jobs
                if (shutdownRequested) {
                    log.info("Shutdown requested, stopping job pickup");
                    break;
                }
                
                // Try to pick up a job
                Optional<Job> jobOpt = pickupNextJob();
                
                if (jobOpt.isPresent()) {
                    Job job = jobOpt.get();
                    synchronized (activeJobLock) {
                        activeJobCount++;
                    }
                    executorService.submit(() -> {
                        try {
                            processJob(job);
                        } finally {
                            synchronized (activeJobLock) {
                                activeJobCount--;
                                activeJobLock.notifyAll();
                            }
                        }
                    });
                } else {
                    // No job available, sleep before next poll
                    Thread.sleep(pollIntervalMs);
                }
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Error in poll loop", e);
                try {
                    Thread.sleep(pollIntervalMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        log.info("Poll loop exited");
    }
    
    @Transactional
    protected Optional<Job> pickupNextJob() {
        Optional<Job> jobOpt = jobRepository.findNextPendingJob(LocalDateTime.now());
        
        if (jobOpt.isPresent()) {
            Job job = jobOpt.get();
            job.setStatus(JobStatus.RUNNING);
            job.setWorkerId(workerId);
            job.setUpdatedAt(LocalDateTime.now());
            jobRepository.save(job);
            
            log.info("Job picked up: id={}, type={}, workerId={}", 
                    job.getId(), job.getType(), workerId);
        }
        
        return jobOpt;
    }
    
    private void processJob(Job job) {
        Timer.Sample sample = Timer.start(meterRegistry);
        
        // Phase 4: Set MDC context for structured log correlation
        MDC.put("jobId", job.getId().toString());
        MDC.put("jobType", job.getType());
        MDC.put("workerId", workerId);
        
        try {
            log.info("Processing job: id={}, type={}, attempt={}/{}", 
                    job.getId(), job.getType(), job.getAttemptCount() + 1, job.getMaxAttempts());
            
            // Get handler for this job type
            JobHandler handler = handlerMap.get(job.getType());
            if (handler == null) {
                throw new IllegalStateException("No handler registered for job type: " + job.getType());
            }
            
            // Execute the job
            handler.handle(job);
            
            // Mark as completed
            markJobCompleted(job);
            
            // Record metrics
            sample.stop(Timer.builder("jobs.processing.duration")
                    .tag("type", job.getType())
                    .tag("status", "success")
                    .register(meterRegistry));
            
            Counter.builder("jobs.completed.total")
                    .tag("type", job.getType())
                    .register(meterRegistry)
                    .increment();
            
        } catch (Exception e) {
            log.error("Job processing failed: id={}, type={}, error={}", 
                    job.getId(), job.getType(), e.getMessage(), e);
            
            // Handle failure and retry logic
            handleJobFailure(job, e.getMessage());
            
            // Record metrics
            sample.stop(Timer.builder("jobs.processing.duration")
                    .tag("type", job.getType())
                    .tag("status", "failed")
                    .register(meterRegistry));
            
            Counter.builder("jobs.failed.total")
                    .tag("type", job.getType())
                    .register(meterRegistry)
                    .increment();
        } finally {
            // Phase 4: Clear job-specific MDC context after processing
            MDC.remove("jobId");
            MDC.remove("jobType");
        }
    }
    
    @Transactional
    protected void markJobCompleted(Job job) {
        Job managedJob = jobRepository.findById(job.getId()).orElseThrow();
        managedJob.setStatus(JobStatus.COMPLETED);
        managedJob.setUpdatedAt(LocalDateTime.now());
        managedJob.setFailureReason(null);
        jobRepository.save(managedJob);
        
        log.info("Job completed: id={}, type={}, workerId={}", 
                job.getId(), job.getType(), workerId);
        
        // Phase 3: Unblock any child jobs waiting on this parent
        int unblocked = jobDependencyService.checkAndUnblockChildren(job.getId());
        if (unblocked > 0) {
            log.info("Unblocked {} child job(s) after parent {} completed", unblocked, job.getId());
        }
    }
    
    @Transactional
    protected void handleJobFailure(Job job, String errorMessage) {
        Job managedJob = jobRepository.findById(job.getId()).orElseThrow();
        retryService.handleJobFailure(managedJob, errorMessage);
    }
}
