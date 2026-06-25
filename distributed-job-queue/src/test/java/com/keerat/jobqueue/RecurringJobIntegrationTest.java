package com.keerat.jobqueue;

import com.keerat.jobqueue.api.dto.CreateRecurringJobRequest;
import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.domain.RecurringJob;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.repository.RecurringJobRepository;
import com.keerat.jobqueue.service.RecurringJobService;
import com.keerat.jobqueue.worker.RecurringJobScheduler;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for Phase 3: Recurring Jobs feature.
 * Uses real PostgreSQL via Testcontainers.
 */
@SpringBootTest
@Testcontainers
class RecurringJobIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15")
            .withDatabaseName("jobqueue_recurring_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("worker.enabled", () -> "false");
    }

    @Autowired
    private RecurringJobRepository recurringJobRepository;

    @Autowired
    private RecurringJobService recurringJobService;

    @Autowired
    private RecurringJobScheduler recurringJobScheduler;

    @Autowired
    private JobRepository jobRepository;

    @BeforeEach
    void setUp() {
        jobRepository.deleteAll();
        recurringJobRepository.deleteAll();
    }

    @Test
    void testCreateRecurringJobComputesNextRunAt() {
        // Given
        CreateRecurringJobRequest request = new CreateRecurringJobRequest();
        request.setName("test-hourly");
        request.setType("EMAIL");
        request.setCronExpression("0 * * * *"); // Every hour
        request.setPriority(5);
        request.setMaxAttempts(3);
        request.setTimezone("UTC");

        // When
        RecurringJob created = recurringJobService.createRecurringJob(request);

        // Then
        assertThat(created.getId()).isNotNull();
        assertThat(created.getName()).isEqualTo("test-hourly");
        assertThat(created.getNextRunAt()).isAfter(LocalDateTime.now());
        assertThat(created.getEnabled()).isTrue();
    }

    @Test
    void testInvalidCronExpressionThrowsException() {
        // Given
        CreateRecurringJobRequest request = new CreateRecurringJobRequest();
        request.setName("bad-cron");
        request.setType("EMAIL");
        request.setCronExpression("not-a-cron");

        // When / Then
        assertThatThrownBy(() -> recurringJobService.createRecurringJob(request))
                .isInstanceOf(Exception.class);
    }

    @Test
    void testSchedulerFiresDueJob() {
        // Given: create a recurring job with next_run_at in the past
        RecurringJob schedule = RecurringJob.builder()
                .name("due-job")
                .type("EMAIL")
                .cronExpression("*/5 * * * *")
                .priority(5)
                .maxAttempts(3)
                .enabled(true)
                .timezone("UTC")
                .nextRunAt(LocalDateTime.now().minusMinutes(1)) // Already due
                .build();
        recurringJobRepository.save(schedule);

        long jobsBefore = jobRepository.count();

        // When: scheduler runs
        recurringJobScheduler.fireDueRecurringJobs();

        // Then: a new job should have been spawned
        long jobsAfter = jobRepository.count();
        assertThat(jobsAfter).isEqualTo(jobsBefore + 1);

        List<Job> createdJobs = jobRepository.findByStatus(JobStatus.PENDING);
        assertThat(createdJobs).anyMatch(j -> j.getType().equals("EMAIL"));
    }

    @Test
    void testSchedulerUpdatesNextRunAt() {
        // Given
        RecurringJob schedule = RecurringJob.builder()
                .name("nextrun-update-test")
                .type("DATA_SYNC")
                .cronExpression("*/10 * * * *")
                .priority(5)
                .maxAttempts(3)
                .enabled(true)
                .timezone("UTC")
                .nextRunAt(LocalDateTime.now().minusSeconds(30))
                .build();
        schedule = recurringJobRepository.save(schedule);

        // When
        recurringJobScheduler.fireDueRecurringJobs();

        // Then: next_run_at should have advanced
        RecurringJob updated = recurringJobRepository.findById(schedule.getId()).orElseThrow();
        assertThat(updated.getLastRunAt()).isNotNull();
        assertThat(updated.getNextRunAt()).isAfter(LocalDateTime.now());
    }

    @Test
    void testDisabledScheduleIsNotFired() {
        // Given
        RecurringJob schedule = RecurringJob.builder()
                .name("disabled-job")
                .type("EMAIL")
                .cronExpression("*/5 * * * *")
                .priority(5)
                .maxAttempts(3)
                .enabled(false) // disabled!
                .timezone("UTC")
                .nextRunAt(LocalDateTime.now().minusMinutes(5))
                .build();
        recurringJobRepository.save(schedule);

        long jobsBefore = jobRepository.count();

        // When
        recurringJobScheduler.fireDueRecurringJobs();

        // Then: no new jobs should appear
        assertThat(jobRepository.count()).isEqualTo(jobsBefore);
    }

    @Test
    void testEnableRecurringJob() {
        // Given: disabled job
        CreateRecurringJobRequest request = new CreateRecurringJobRequest();
        request.setName("enable-me");
        request.setType("DATA_SYNC");
        request.setCronExpression("0 0 * * *");
        request.setEnabled(false);
        RecurringJob created = recurringJobService.createRecurringJob(request);

        // When
        RecurringJob enabled = recurringJobService.enable(created.getId()).orElseThrow();

        // Then
        assertThat(enabled.getEnabled()).isTrue();
        assertThat(enabled.getNextRunAt()).isAfter(LocalDateTime.now());
    }

    @Test
    void testDeleteRecurringJob() {
        // Given
        CreateRecurringJobRequest request = new CreateRecurringJobRequest();
        request.setName("delete-me");
        request.setType("EMAIL");
        request.setCronExpression("0 * * * *");
        RecurringJob created = recurringJobService.createRecurringJob(request);

        // When
        boolean deleted = recurringJobService.delete(created.getId());

        // Then
        assertThat(deleted).isTrue();
        assertThat(recurringJobRepository.findById(created.getId())).isEmpty();
    }
}
