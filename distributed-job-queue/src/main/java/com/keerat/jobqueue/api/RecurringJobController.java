package com.keerat.jobqueue.api;

import com.keerat.jobqueue.api.dto.CreateRecurringJobRequest;
import com.keerat.jobqueue.domain.RecurringJob;
import com.keerat.jobqueue.service.RecurringJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST API for managing recurring job schedules.
 *
 * Endpoints:
 *   POST   /api/recurring-jobs              → create schedule
 *   GET    /api/recurring-jobs              → list all schedules
 *   GET    /api/recurring-jobs/{id}         → get schedule by ID
 *   DELETE /api/recurring-jobs/{id}         → delete schedule
 *   POST   /api/recurring-jobs/{id}/enable  → enable schedule
 *   POST   /api/recurring-jobs/{id}/disable → disable schedule
 */
@RestController
@RequestMapping("/api/recurring-jobs")
@RequiredArgsConstructor
public class RecurringJobController {

    private final RecurringJobService recurringJobService;

    /**
     * Create a new recurring job schedule.
     * POST /api/recurring-jobs
     *
     * Request body example:
     * {
     *   "name": "hourly-report",
     *   "type": "REPORT_GENERATION",
     *   "cronExpression": "0 * * * *",
     *   "priority": 8,
     *   "maxAttempts": 3,
     *   "timezone": "Asia/Kolkata",
     *   "payload": { "format": "PDF" }
     * }
     */
    @PostMapping
    public ResponseEntity<?> createRecurringJob(@RequestBody CreateRecurringJobRequest request) {
        try {
            RecurringJob created = recurringJobService.createRecurringJob(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * List all recurring job schedules (enabled and disabled).
     * GET /api/recurring-jobs
     */
    @GetMapping
    public ResponseEntity<List<RecurringJob>> listRecurringJobs() {
        return ResponseEntity.ok(recurringJobService.listAll());
    }

    /**
     * Get a single recurring job schedule by ID.
     * GET /api/recurring-jobs/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<RecurringJob> getRecurringJob(@PathVariable UUID id) {
        return recurringJobService.getById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Delete a recurring job schedule.
     * DELETE /api/recurring-jobs/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRecurringJob(@PathVariable UUID id) {
        boolean deleted = recurringJobService.delete(id);
        return deleted ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    /**
     * Enable a recurring job schedule.
     * POST /api/recurring-jobs/{id}/enable
     */
    @PostMapping("/{id}/enable")
    public ResponseEntity<?> enableRecurringJob(@PathVariable UUID id) {
        return recurringJobService.enable(id)
                .map(job -> (ResponseEntity<?>) ResponseEntity.ok(job))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Disable a recurring job schedule.
     * POST /api/recurring-jobs/{id}/disable
     */
    @PostMapping("/{id}/disable")
    public ResponseEntity<?> disableRecurringJob(@PathVariable UUID id) {
        return recurringJobService.disable(id)
                .map(job -> (ResponseEntity<?>) ResponseEntity.ok(job))
                .orElse(ResponseEntity.notFound().build());
    }
}
