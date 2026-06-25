package com.keerat.jobqueue.service;

import com.keerat.jobqueue.domain.RecurringJob;
import com.keerat.jobqueue.api.dto.CreateRecurringJobRequest;
import com.keerat.jobqueue.repository.RecurringJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages recurring job schedules — CRUD and next-run computation.
 * The actual firing of jobs is handled by {@link com.keerat.jobqueue.worker.RecurringJobScheduler}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RecurringJobService {

    private final RecurringJobRepository recurringJobRepository;

    /**
     * Create a new recurring job schedule.
     * Validates the cron expression and computes the first next_run_at.
     */
    @Transactional
    public RecurringJob createRecurringJob(CreateRecurringJobRequest request) {
        // Validate cron expression — throws IllegalArgumentException if invalid
        String springCron = toSpringCron(request.getCronExpression());
        CronExpression cron = CronExpression.parse(springCron);

        LocalDateTime nextRunAt = computeNextRunAt(cron, request.getTimezone());

        RecurringJob job = RecurringJob.builder()
                .name(request.getName())
                .type(request.getType())
                .payload(request.getPayload())
                .cronExpression(request.getCronExpression())
                .priority(request.getPriority() != null ? request.getPriority() : 5)
                .maxAttempts(request.getMaxAttempts() != null ? request.getMaxAttempts() : 3)
                .enabled(request.getEnabled() != null ? request.getEnabled() : true)
                .timezone(request.getTimezone() != null ? request.getTimezone() : "UTC")
                .nextRunAt(nextRunAt)
                .build();

        RecurringJob saved = recurringJobRepository.save(job);
        log.info("Recurring job created: name={}, type={}, cron={}, nextRunAt={}",
                saved.getName(), saved.getType(), saved.getCronExpression(), saved.getNextRunAt());
        return saved;
    }

    /**
     * List all recurring job schedules (enabled and disabled).
     */
    @Transactional(readOnly = true)
    public List<RecurringJob> listAll() {
        return recurringJobRepository.findAll();
    }

    /**
     * Get a single recurring job schedule by ID.
     */
    @Transactional(readOnly = true)
    public Optional<RecurringJob> getById(UUID id) {
        return recurringJobRepository.findById(id);
    }

    /**
     * Enable a recurring job schedule.
     */
    @Transactional
    public Optional<RecurringJob> enable(UUID id) {
        return recurringJobRepository.findById(id).map(job -> {
            if (!job.getEnabled()) {
                job.setEnabled(true);
                // Recompute next_run_at from now so it doesn't fire for all missed intervals
                String springCron = toSpringCron(job.getCronExpression());
                CronExpression cron = CronExpression.parse(springCron);
                job.setNextRunAt(computeNextRunAt(cron, job.getTimezone()));
                log.info("Recurring job enabled: name={}, nextRunAt={}", job.getName(), job.getNextRunAt());
            }
            return recurringJobRepository.save(job);
        });
    }

    /**
     * Disable a recurring job schedule.
     */
    @Transactional
    public Optional<RecurringJob> disable(UUID id) {
        return recurringJobRepository.findById(id).map(job -> {
            job.setEnabled(false);
            log.info("Recurring job disabled: name={}", job.getName());
            return recurringJobRepository.save(job);
        });
    }

    /**
     * Delete a recurring job schedule by ID.
     */
    @Transactional
    public boolean delete(UUID id) {
        if (recurringJobRepository.existsById(id)) {
            recurringJobRepository.deleteById(id);
            log.info("Recurring job deleted: id={}", id);
            return true;
        }
        return false;
    }

    /**
     * Update last_run_at and compute the next next_run_at after a job fires.
     * Called by the scheduler after spawning the job.
     */
    @Transactional
    public void recordExecution(RecurringJob recurringJob) {
        recurringJob.setLastRunAt(LocalDateTime.now());
        String springCron = toSpringCron(recurringJob.getCronExpression());
        CronExpression cron = CronExpression.parse(springCron);
        LocalDateTime next = computeNextRunAt(cron, recurringJob.getTimezone());
        recurringJob.setNextRunAt(next);
        recurringJobRepository.save(recurringJob);
        log.debug("Recurring job executed: name={}, nextRunAt={}", recurringJob.getName(), next);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /**
     * Converts a 5-field Unix cron expression to a 6-field Spring cron expression
     * by prepending "0" (seconds = 0).
     * Input:  "*/5 * * * *"
     * Output: "0 */5 * * * *"
     */
    public static String toSpringCron(String unixCron) {
        if (unixCron == null || unixCron.isBlank()) {
            throw new IllegalArgumentException("Cron expression must not be blank");
        }
        String trimmed = unixCron.trim();
        // If already 6 fields (Spring format), use as-is
        long fieldCount = trimmed.chars().filter(c -> c == ' ').count() + 1;
        return fieldCount == 5 ? "0 " + trimmed : trimmed;
    }

    private LocalDateTime computeNextRunAt(CronExpression cron, String timezone) {
        ZoneId zone = ZoneId.of(timezone != null ? timezone : "UTC");
        ZonedDateTime now = ZonedDateTime.now(zone);
        ZonedDateTime next = cron.next(now);
        if (next == null) {
            throw new IllegalArgumentException("Cron expression never fires");
        }
        return next.withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }
}
