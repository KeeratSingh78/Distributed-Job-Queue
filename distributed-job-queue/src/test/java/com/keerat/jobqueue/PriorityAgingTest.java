package com.keerat.jobqueue;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.service.PriorityAgingService;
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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for Phase 3: Priority Aging feature.
 * Verifies that long-waiting PENDING jobs get their priority boosted.
 */
@SpringBootTest
@Testcontainers
class PriorityAgingTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15")
            .withDatabaseName("jobqueue_aging_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("worker.enabled", () -> "false");
        // Short threshold for testing
        registry.add("priority.aging.wait-threshold-minutes", () -> "0");
        registry.add("priority.aging.boost-amount", () -> "2");
        registry.add("priority.aging.max-priority", () -> "10");
    }

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private PriorityAgingService priorityAgingService;

    @BeforeEach
    void setUp() {
        jobRepository.deleteAll();
    }

    @Test
    void testOldLowPriorityJobGetsBoosted() {
        // Given: low-priority PENDING job created in the past
        Job oldJob = Job.builder()
                .type("EMAIL")
                .payload(Map.of("to", "test@example.com"))
                .status(JobStatus.PENDING)
                .priority(2)
                .maxAttempts(3)
                .attemptCount(0)
                .runAt(LocalDateTime.now())
                .build();
        oldJob = jobRepository.save(oldJob);

        int priorityBefore = oldJob.getPriority();

        // When: aging runs
        priorityAgingService.boostStaleJobPriorities();

        // Then: priority should have increased by boost-amount (2)
        Job updated = jobRepository.findById(oldJob.getId()).orElseThrow();
        assertThat(updated.getPriority()).isEqualTo(priorityBefore + 2);
    }

    @Test
    void testPriorityIsCapAtMaxPriority() {
        // Given: job at priority 9, boost of 2 → should cap at 10 not go to 11
        Job highJob = Job.builder()
                .type("DATA_SYNC")
                .payload(Map.of())
                .status(JobStatus.PENDING)
                .priority(9)
                .maxAttempts(3)
                .attemptCount(0)
                .runAt(LocalDateTime.now())
                .build();
        highJob = jobRepository.save(highJob);

        // When
        priorityAgingService.boostStaleJobPriorities();

        // Then: capped at 10
        Job updated = jobRepository.findById(highJob.getId()).orElseThrow();
        assertThat(updated.getPriority()).isEqualTo(10);
    }

    @Test
    void testMaxPriorityJobIsNotBoostedFurther() {
        // Given: job already at max priority 10
        Job maxJob = Job.builder()
                .type("REPORT_GENERATION")
                .payload(Map.of())
                .status(JobStatus.PENDING)
                .priority(10)
                .maxAttempts(3)
                .attemptCount(0)
                .runAt(LocalDateTime.now())
                .build();
        maxJob = jobRepository.save(maxJob);

        // When
        priorityAgingService.boostStaleJobPriorities();

        // Then: stays at 10
        Job updated = jobRepository.findById(maxJob.getId()).orElseThrow();
        assertThat(updated.getPriority()).isEqualTo(10);
    }

    @Test
    void testRunningJobIsNotAffectedByAging() {
        // Given: RUNNING job (not PENDING) should not be boosted
        Job runningJob = Job.builder()
                .type("EMAIL")
                .payload(Map.of())
                .status(JobStatus.RUNNING)
                .priority(3)
                .maxAttempts(3)
                .attemptCount(0)
                .workerId("worker-1")
                .runAt(LocalDateTime.now())
                .build();
        runningJob = jobRepository.save(runningJob);

        // When
        priorityAgingService.boostStaleJobPriorities();

        // Then: priority unchanged
        Job updated = jobRepository.findById(runningJob.getId()).orElseThrow();
        assertThat(updated.getPriority()).isEqualTo(3);
    }

    @Test
    void testMultipleJobsGetBoosted() {
        // Given: 5 low-priority PENDING jobs
        for (int i = 0; i < 5; i++) {
            jobRepository.save(Job.builder()
                    .type("EMAIL").payload(Map.of()).status(JobStatus.PENDING)
                    .priority(1).maxAttempts(3).attemptCount(0)
                    .runAt(LocalDateTime.now()).build());
        }

        // When
        priorityAgingService.boostStaleJobPriorities();

        // Then: all should be boosted
        long boosted = jobRepository.findByStatus(JobStatus.PENDING).stream()
                .filter(j -> j.getPriority() == 3) // 1 + boost(2)
                .count();
        assertThat(boosted).isEqualTo(5);
    }
}
