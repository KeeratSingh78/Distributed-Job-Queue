package com.keerat.jobqueue.worker;

import com.keerat.jobqueue.domain.Worker;
import com.keerat.jobqueue.repository.WorkerRepository;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Worker heartbeat system
 * Updates worker status in database periodically
 */
@Component
@ConditionalOnProperty(name = "worker.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class WorkerHeartbeat {
    
    private final WorkerRepository workerRepository;
    
    @Value("${worker.id}")
    private String workerId;
    
    @PostConstruct
    public void registerWorker() {
        Worker worker = Worker.builder()
                .id(workerId)
                .status("ACTIVE")
                .jobsProcessed(0)
                .lastHeartbeat(LocalDateTime.now())
                .startedAt(LocalDateTime.now())
                .build();
        
        workerRepository.save(worker);
        log.info("Worker registered: workerId={}", workerId);
    }
    
    @Scheduled(fixedDelayString = "${worker.heartbeat-interval-ms:10000}")
    @Transactional
    public void sendHeartbeat() {
        workerRepository.findById(workerId).ifPresent(worker -> {
            worker.setLastHeartbeat(LocalDateTime.now());
            workerRepository.save(worker);
            log.debug("Heartbeat sent: workerId={}", workerId);
        });
    }
    
    @PreDestroy
    public void unregisterWorker() {
        workerRepository.findById(workerId).ifPresent(worker -> {
            worker.setStatus("STOPPED");
            workerRepository.save(worker);
            log.info("Worker unregistered: workerId={}", workerId);
        });
    }
}
