package com.keerat.jobqueue.config;

import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.DeadLetterJobRepository;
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
    private final DeadLetterJobRepository deadLetterJobRepository;
    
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
        
        // Phase 4: Blocked jobs gauge (dependency tracking)
        Gauge.builder("jobs.blocked.count", jobRepository,
                repo -> repo.countByStatus(JobStatus.BLOCKED))
                .description("Number of BLOCKED jobs waiting on parent completion")
                .register(meterRegistry);
        
        // Phase 4: Dead Letter Queue count gauge
        Gauge.builder("jobs.dlq.count", deadLetterJobRepository,
                repo -> repo.count())
                .description("Current number of jobs in the Dead Letter Queue")
                .register(meterRegistry);
        
        // Phase 4: Completed jobs gauge
        Gauge.builder("jobs.completed.count", jobRepository,
                repo -> repo.countByStatus(JobStatus.COMPLETED))
                .description("Total number of COMPLETED jobs")
                .register(meterRegistry);
    }
}
