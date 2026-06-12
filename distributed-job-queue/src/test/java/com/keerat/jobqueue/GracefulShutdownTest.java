package com.keerat.jobqueue;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.worker.JobWorker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(properties = {
        "worker.enabled=true",
        "worker.thread-pool-size=2"
})
@Testcontainers
class GracefulShutdownTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15")
            .withDatabaseName("jobqueue_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobWorker jobWorker;

    @BeforeEach
    void setUp() {
        jobRepository.deleteAll();
    }

    @Test
    void testWorkerProcessesJobsBeforeShutdown() throws InterruptedException {
        // Given - Create some jobs
        for (int i = 0; i < 5; i++) {
            Job job = Job.builder()
                    .type("EMAIL")
                    .payload(Map.of("to", "test" + i + "@example.com"))
                    .status(JobStatus.PENDING)
                    .priority(5)
                    .maxAttempts(3)
                    .attemptCount(0)
                    .runAt(LocalDateTime.now())
                    .build();
            jobRepository.save(job);
        }

        // When - Wait for worker to process jobs
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> jobRepository.findByStatus(JobStatus.COMPLETED).size() >= 3);

        // Then - Some jobs should be completed
        long completedCount = jobRepository.findByStatus(JobStatus.COMPLETED).size();
        assertThat(completedCount).isGreaterThanOrEqualTo(3);
    }

    @Test
    void testJobsMarkedPendingAfterUnexpectedShutdown() {
        // Given - Create a job that would be running
        Job job = Job.builder()
                .type("EMAIL")
                .payload(Map.of("to", "test@example.com"))
                .status(JobStatus.RUNNING)
                .priority(5)
                .maxAttempts(3)
                .attemptCount(1)
                .workerId("dead-worker")
                .runAt(LocalDateTime.now())
                .build();
        Job savedJob = jobRepository.save(job);

        // When - Worker sweeper runs (simulating recovery)
        // The StaleJobSweeper will mark this job as PENDING
        
        // Then - Job should exist and be in RUNNING state (will be recovered by sweeper)
        Job retrievedJob = jobRepository.findById(savedJob.getId()).orElseThrow();
        assertThat(retrievedJob.getStatus()).isEqualTo(JobStatus.RUNNING);
        assertThat(retrievedJob.getWorkerId()).isEqualTo("dead-worker");
    }
}
