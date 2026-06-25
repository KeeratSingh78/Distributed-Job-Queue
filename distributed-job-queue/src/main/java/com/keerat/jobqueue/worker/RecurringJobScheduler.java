package com.keerat.jobqueue.worker;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.domain.RecurringJob;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.repository.RecurringJobRepository;
import com.keerat.jobqueue.service.RecurringJobService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Polls for due recurring job schedules and spawns regular Job instances.
 *
 * Runs every 10 seconds. For each enabled RecurringJob whose next_run_at <= now:
 *   1. Create a regular Job from the template (in its own transaction)
 *   2. Update last_run_at and compute the next next_run_at (in its own transaction)
 *
 * Why separate transactions?
 * - spawnJob + recordExecution are split so that a failure in recordExecution
 *   doesn't roll back the already-spawned job.
 * - The outer method is NOT @Transactional — it just loops and delegates.
 *
 * This component is always active (not gated by worker.enabled) because it only
 * creates jobs — it doesn't process them. Workers pick up the spawned jobs normally.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RecurringJobScheduler {

    private final RecurringJobRepository recurringJobRepository;
    private final JobRepository jobRepository;
    private final RecurringJobService recurringJobService;

    /**
     * Check for due recurring jobs every 10 seconds.
     * Not @Transactional itself — each delegate method has its own transaction.
     */
    @Scheduled(fixedDelay = 10_000)
    public void fireDueRecurringJobs() {
        // Read due jobs in a short read-only transaction
        List<RecurringJob> dueJobs = loadDueJobs();

        int fired = 0;
        for (RecurringJob schedule : dueJobs) {
            try {
                spawnJobInTransaction(schedule);
                recurringJobService.recordExecution(schedule);
                fired++;
            } catch (Exception e) {
                log.error("Failed to fire recurring job: name={}, error={}",
                        schedule.getName(), e.getMessage(), e);
            }
        }

        if (fired > 0) {
            log.info("Fired {} recurring job(s)", fired);
        }
    }

    /**
     * Loads due recurring jobs in a read-only transaction.
     */
    @Transactional(readOnly = true)
    protected List<RecurringJob> loadDueJobs() {
        return recurringJobRepository.findDueRecurringJobs(LocalDateTime.now());
    }

    /**
     * Spawns a single Job from the recurring schedule in its own transaction.
     * REQUIRES_NEW ensures this commits independently of any caller transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void spawnJobInTransaction(RecurringJob schedule) {
        Job job = Job.builder()
                .type(schedule.getType())
                .payload(schedule.getPayload())
                .priority(schedule.getPriority())
                .maxAttempts(schedule.getMaxAttempts())
                .status(JobStatus.PENDING)
                .attemptCount(0)
                .recurringJobId(schedule.getId())
                .runAt(LocalDateTime.now())
                .build();

        Job saved = jobRepository.save(job);
        log.info("Recurring job fired: schedule='{}', jobId={}, type={}",
                schedule.getName(), saved.getId(), saved.getType());
    }
}
