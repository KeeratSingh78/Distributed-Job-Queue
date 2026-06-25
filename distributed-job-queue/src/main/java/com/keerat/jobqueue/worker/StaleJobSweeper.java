package com.keerat.jobqueue.worker;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.domain.Worker;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.repository.WorkerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Background sweeper that reclaims jobs from dead workers
 * Runs periodically to find workers that haven't sent heartbeat
 * and resets their RUNNING jobs back to PENDING
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StaleJobSweeper {
    
    private final WorkerRepository workerRepository;
    private final JobRepository jobRepository;
    
    @Value("${worker.stale-threshold-seconds:30}")
    private long staleThresholdSeconds;
    
    /**
     * Run every 30 seconds to check for stale workers
     */
    @Scheduled(fixedDelay = 30000)
    @Transactional
    public void sweepStaleJobs() {
        LocalDateTime threshold = LocalDateTime.now().minusSeconds(staleThresholdSeconds);
        
        // Find workers that haven't sent heartbeat recently
        List<Worker> staleWorkers = workerRepository.findStaleWorkers(threshold);
        
        if (staleWorkers.isEmpty()) {
            return;
        }
        
        List<String> staleWorkerIds = staleWorkers.stream()
                .map(Worker::getId)
                .collect(Collectors.toList());
        
        log.warn("Found {} stale workers: {}", staleWorkerIds.size(), staleWorkerIds);
        
        // Find all RUNNING jobs assigned to these stale workers
        List<Job> staleJobs = jobRepository.findRunningJobsByWorkerIds(staleWorkerIds);
        
        if (staleJobs.isEmpty()) {
            log.info("No stale jobs found for dead workers");
            return;
        }
        
        // Reset these jobs back to PENDING so they can be picked up again
        for (Job job : staleJobs) {
            // Phase 4: Set MDC context for structured log correlation
            MDC.put("jobId", job.getId().toString());
            MDC.put("jobType", job.getType());
            
            job.setStatus(JobStatus.PENDING);
            job.setWorkerId(null);
            job.setUpdatedAt(LocalDateTime.now());
            jobRepository.save(job);
            
            log.warn("Job reclaimed from dead worker: jobId={}, oldWorkerId={}", 
                    job.getId(), job.getWorkerId());
            
            // Phase 4: Clear job-specific MDC
            MDC.remove("jobId");
            MDC.remove("jobType");
        }
        
        log.info("Reclaimed {} jobs from {} dead workers", 
                staleJobs.size(), staleWorkerIds.size());
    }
}
