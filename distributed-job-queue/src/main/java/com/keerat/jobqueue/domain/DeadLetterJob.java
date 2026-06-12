package com.keerat.jobqueue.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "dead_letter_jobs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeadLetterJob {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    
    @Column(name = "original_job_id", nullable = false)
    private UUID originalJobId;
    
    @Column(length = 100)
    private String type;
    
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> payload;
    
    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;
    
    @Column(name = "attempt_count")
    private Integer attemptCount;
    
    @Column(name = "failed_at")
    private LocalDateTime failedAt = LocalDateTime.now();
    
    @PrePersist
    protected void onCreate() {
        if (failedAt == null) {
            failedAt = LocalDateTime.now();
        }
    }
}
