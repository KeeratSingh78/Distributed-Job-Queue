package com.keerat.jobqueue.api.dto;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobResponse {
    
    private UUID id;
    private String type;
    private Map<String, Object> payload;
    private JobStatus status;
    private Integer priority;
    private Integer attemptCount;
    private Integer maxAttempts;
    private LocalDateTime nextRetryAt;
    private String workerId;
    private String failureReason;
    private LocalDateTime runAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** Phase 3: Present when this is a child job in a dependency chain */
    private UUID parentJobId;

    /** Phase 3: Present when this job was spawned by a recurring schedule */
    private UUID recurringJobId;
    
    public static JobResponse fromJob(Job job) {
        return JobResponse.builder()
                .id(job.getId())
                .type(job.getType())
                .payload(job.getPayload())
                .status(job.getStatus())
                .priority(job.getPriority())
                .attemptCount(job.getAttemptCount())
                .maxAttempts(job.getMaxAttempts())
                .nextRetryAt(job.getNextRetryAt())
                .workerId(job.getWorkerId())
                .failureReason(job.getFailureReason())
                .runAt(job.getRunAt())
                .createdAt(job.getCreatedAt())
                .updatedAt(job.getUpdatedAt())
                .parentJobId(job.getParentJobId())
                .recurringJobId(job.getRecurringJobId())
                .build();
    }
}

