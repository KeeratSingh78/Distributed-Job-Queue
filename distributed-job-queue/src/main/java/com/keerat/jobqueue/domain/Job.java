package com.keerat.jobqueue.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "jobs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Job {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    
    @Column(nullable = false, length = 100)
    private String type;
    
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> payload;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private JobStatus status = JobStatus.PENDING;
    
    @Column(nullable = false)
    private Integer priority = 5;
    
    @Column(name = "attempt_count", nullable = false)
    private Integer attemptCount = 0;
    
    @Column(name = "max_attempts", nullable = false)
    private Integer maxAttempts = 3;
    
    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;
    
    @Column(name = "run_at")
    private LocalDateTime runAt = LocalDateTime.now();
    
    @Column(name = "worker_id", length = 100)
    private String workerId;
    
    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;
    
    /**
     * Phase 3: Parent job ID for dependency tracking.
     * Job stays BLOCKED until parent job completes.
     */
    @Column(name = "parent_job_id")
    private UUID parentJobId;
    
    /**
     * Phase 3: Link back to the recurring job schedule that spawned this job.
     */
    @Column(name = "recurring_job_id")
    private UUID recurringJobId;
    
    /**
     * Phase 3: Rate limit key for per-type throttling (e.g., "EMAIL:user@example.com").
     */
    @Column(name = "rate_limit_key", length = 200)
    private String rateLimitKey;
    
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();
    
    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
    
    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (updatedAt == null) {
            updatedAt = LocalDateTime.now();
        }
        if (runAt == null) {
            runAt = LocalDateTime.now();
        }
    }
}

