package com.keerat.jobqueue.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "workers")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Worker {
    
    @Id
    @Column(length = 100)
    private String id;
    
    @Column(name = "last_heartbeat")
    private LocalDateTime lastHeartbeat = LocalDateTime.now();
    
    @Column(length = 20)
    private String status = "ACTIVE";
    
    @Column(name = "jobs_processed")
    private Integer jobsProcessed = 0;
    
    @Column(name = "started_at")
    private LocalDateTime startedAt = LocalDateTime.now();
    
    @PrePersist
    protected void onCreate() {
        if (lastHeartbeat == null) {
            lastHeartbeat = LocalDateTime.now();
        }
        if (startedAt == null) {
            startedAt = LocalDateTime.now();
        }
    }
}
