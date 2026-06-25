package com.keerat.jobqueue.api.dto;

import lombok.Data;

import java.util.Map;

/**
 * Request DTO for creating a recurring job schedule.
 * Example cron expressions:
 *   "0 * * * *"    - every hour at :00
 *   "*/5 * * * *"  - every 5 minutes
 *   "0 9 * * MON"  - every Monday at 09:00
 */
@Data
public class CreateRecurringJobRequest {

    /** Unique name for this schedule (e.g. "hourly-report", "nightly-sync") */
    private String name;

    /** Job type to dispatch (must match a registered JobHandler) */
    private String type;

    /** Job payload (same structure as one-off jobs) */
    private Map<String, Object> payload;

    /**
     * Standard 5-field cron expression.
     * Spring's CronExpression follows: second minute hour day-of-month month day-of-week
     * BUT this DTO accepts the more common Unix 5-field form (no seconds):
     *   minute hour day-of-month month day-of-week
     */
    private String cronExpression;

    /** Priority for spawned jobs (1–10, default 5) */
    private Integer priority = 5;

    /** Max attempts for spawned jobs (default 3) */
    private Integer maxAttempts = 3;

    /** IANA timezone (default "UTC") */
    private String timezone = "UTC";

    /** Whether the schedule is initially active (default true) */
    private Boolean enabled = true;
}
