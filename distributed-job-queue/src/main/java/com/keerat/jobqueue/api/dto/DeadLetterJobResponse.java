package com.keerat.jobqueue.api.dto;

import com.keerat.jobqueue.domain.DeadLetterJob;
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
public class DeadLetterJobResponse {
    
    private UUID id;
    private UUID originalJobId;
    private String type;
    private Map<String, Object> payload;
    private String failureReason;
    private Integer attemptCount;
    private LocalDateTime failedAt;
    
    public static DeadLetterJobResponse fromDeadLetterJob(DeadLetterJob dlq) {
        return DeadLetterJobResponse.builder()
                .id(dlq.getId())
                .originalJobId(dlq.getOriginalJobId())
                .type(dlq.getType())
                .payload(dlq.getPayload())
                .failureReason(dlq.getFailureReason())
                .attemptCount(dlq.getAttemptCount())
                .failedAt(dlq.getFailedAt())
                .build();
    }
}
