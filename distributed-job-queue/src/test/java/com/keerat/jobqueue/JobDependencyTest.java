package com.keerat.jobqueue;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.service.JobDependencyService;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for Phase 3: Job Dependencies feature.
 * Tests parent/child relationships and automatic unblocking.
 */
@SpringBootTest
@Testcontainers
class JobDependencyTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15")
            .withDatabaseName("jobqueue_dep_test")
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
    private JobRepository jobRepository;

    @Autowired
    private JobDependencyService jobDependencyService;

    @BeforeEach
    void setUp() {
        jobRepository.deleteAll();
    }

    @Test
    void testChildJobIsCreatedAsBlocked() {
        // Given: a parent job
        Job parent = createJob("REPORT_GENERATION", 8, JobStatus.PENDING);
        parent = jobRepository.save(parent);

        // When: create a child job
        Job child = Job.builder()
                .type("EMAIL")
                .payload(Map.of("to", "user@example.com"))
                .status(JobStatus.BLOCKED)
                .priority(5)
                .maxAttempts(3)
                .runAt(LocalDateTime.now())
                .parentJobId(parent.getId())
                .build();
        child = jobRepository.save(child);

        // Then: child is BLOCKED
        assertThat(child.getStatus()).isEqualTo(JobStatus.BLOCKED);
        assertThat(child.getParentJobId()).isEqualTo(parent.getId());
    }

    @Test
    void testChildBecomesReadyWhenParentCompletes() {
        // Given: parent + BLOCKED child
        Job parent = jobRepository.save(createJob("REPORT_GENERATION", 8, JobStatus.RUNNING));
        Job child = jobRepository.save(Job.builder()
                .type("EMAIL")
                .payload(Map.of("to", "user@example.com"))
                .status(JobStatus.BLOCKED)
                .priority(5)
                .maxAttempts(3)
                .runAt(LocalDateTime.now())
                .parentJobId(parent.getId())
                .build());

        // When: parent completes → unblock children
        int unblocked = jobDependencyService.checkAndUnblockChildren(parent.getId());

        // Then: child should now be PENDING
        assertThat(unblocked).isEqualTo(1);
        Job updatedChild = jobRepository.findById(child.getId()).orElseThrow();
        assertThat(updatedChild.getStatus()).isEqualTo(JobStatus.PENDING);
    }

    @Test
    void testMultipleChildrenAreAllUnblocked() {
        // Given: one parent, three blocked children
        Job parent = jobRepository.save(createJob("REPORT_GENERATION", 9, JobStatus.RUNNING));

        for (int i = 0; i < 3; i++) {
            jobRepository.save(Job.builder()
                    .type("EMAIL")
                    .payload(Map.of("recipient", "user" + i + "@example.com"))
                    .status(JobStatus.BLOCKED)
                    .priority(5)
                    .maxAttempts(3)
                    .runAt(LocalDateTime.now())
                    .parentJobId(parent.getId())
                    .build());
        }

        // When
        int unblocked = jobDependencyService.checkAndUnblockChildren(parent.getId());

        // Then: all three children become PENDING
        assertThat(unblocked).isEqualTo(3);
        List<Job> children = jobDependencyService.getChildJobs(parent.getId());
        assertThat(children).allMatch(j -> j.getStatus() == JobStatus.PENDING);
    }

    @Test
    void testNoChildrenUnblockedWhenNoneExist() {
        // Given: a job with no children
        Job lone = jobRepository.save(createJob("DATA_SYNC", 5, JobStatus.COMPLETED));

        // When
        int unblocked = jobDependencyService.checkAndUnblockChildren(lone.getId());

        // Then
        assertThat(unblocked).isEqualTo(0);
    }

    @Test
    void testGetChildJobs() {
        // Given
        Job parent = jobRepository.save(createJob("REPORT_GENERATION", 8, JobStatus.PENDING));
        Job child1 = jobRepository.save(Job.builder()
                .type("EMAIL").payload(Map.of()).status(JobStatus.BLOCKED)
                .priority(5).maxAttempts(3).runAt(LocalDateTime.now())
                .parentJobId(parent.getId()).build());
        Job child2 = jobRepository.save(Job.builder()
                .type("DATA_SYNC").payload(Map.of()).status(JobStatus.BLOCKED)
                .priority(3).maxAttempts(3).runAt(LocalDateTime.now())
                .parentJobId(parent.getId()).build());

        // When
        List<Job> children = jobDependencyService.getChildJobs(parent.getId());

        // Then
        assertThat(children).hasSize(2);
        assertThat(children).extracting("id").containsExactlyInAnyOrder(child1.getId(), child2.getId());
    }

    @Test
    void testValidateParentRejectsCompletedParent() {
        // Given: completed parent (cannot add children)
        Job completed = jobRepository.save(createJob("REPORT_GENERATION", 8, JobStatus.COMPLETED));

        // When / Then
        assertThatThrownBy(() -> jobDependencyService.validateParent(completed.getId()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("COMPLETED");
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    private Job createJob(String type, int priority, JobStatus status) {
        return Job.builder()
                .type(type)
                .payload(Map.of("test", "data"))
                .status(status)
                .priority(priority)
                .maxAttempts(3)
                .attemptCount(0)
                .runAt(LocalDateTime.now())
                .build();
    }
}
