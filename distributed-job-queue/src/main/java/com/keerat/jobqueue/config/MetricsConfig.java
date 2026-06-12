package com.keerat.jobqueue.config;

import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.repository.WorkerRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;

@Configuration
@EnableScheduling
@RequiredArgsConstructor
public class MetricsConfig {
    
    private final MeterRegistry meterRegistry;
    private final JobRepository jobRepository;
    private final WorkerRepository workerRepository;
    
    @PostConstruct
    public void setupMetrics() {
        // Queue depth gauge - PENDING jobs
        Gauge.builder("jobs.queue.depth", jobRepository, 
                repo -> repo.countByStatus(JobStatus.PENDING))
                .description("Number of PENDING jobs in queue")
                .register(meterRegistry);
        
        // Running jobs gauge
        Gauge.builder("jobs.running.count", jobRepository,
                repo -> repo.countByStatus(JobStatus.RUNNING))
                .description("Number of RUNNING jobs")
                .register(meterRegistry);
        
        // Failed jobs gauge
        Gauge.builder("jobs.failed.count", jobRepository,
                repo -> repo.countByStatus(JobStatus.FAILED))
                .description("Number of FAILED jobs waiting for retry")
                .register(meterRegistry);
        
        // Active workers gauge
        Gauge.builder("workers.active.count", workerRepository,
                repo -> repo.countActiveWorkers(LocalDateTime.now().minusSeconds(30)))
                .description("Number of active workers")
                .register(meterRegistry);
    }
}
