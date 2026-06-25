package com.keerat.jobqueue;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.exception.RateLimitExceededException;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.service.RateLimitService;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for Phase 3: Rate Limiting feature.
 * Tests per-type sliding-window rate enforcement.
 */
@SpringBootTest
@Testcontainers
class RateLimitTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15")
            .withDatabaseName("jobqueue_rl_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("worker.enabled", () -> "false");
        // Low limits for testing
        registry.add("rate-limit.enabled", () -> "true");
        registry.add("rate-limit.window-seconds", () -> "60");
        registry.add("rate-limit.default-max-per-minute", () -> "5");
    }

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private RateLimitService rateLimitService;

    @BeforeEach
    void setUp() {
        jobRepository.deleteAll();
    }

    @Test
    void testBelowLimitAllowsSubmission() {
        // Given: 3 recent EMAIL jobs (below default limit of 5)
        createRecentJobs("EMAIL", 3);

        // When / Then: should NOT throw
        rateLimitService.checkRateLimit("EMAIL"); // Should pass
    }

    @Test
    void testAtLimitBlocksSubmission() {
        // Given: 5 recent EMAIL jobs (at default limit of 5)
        createRecentJobs("EMAIL", 5);

        // When / Then: should throw RateLimitExceededException
        assertThatThrownBy(() -> rateLimitService.checkRateLimit("EMAIL"))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("EMAIL")
                .hasMessageContaining("5");
    }

    @Test
    void testDifferentTypesHaveIndependentLimits() {
        // Given: 5 EMAIL jobs (at limit)
        createRecentJobs("EMAIL", 5);

        // When: check a different type
        // Then: DATA_SYNC should still be allowed (different type, no records)
        rateLimitService.checkRateLimit("DATA_SYNC"); // Should NOT throw
    }

    @Test
    void testRateLimitExceptionCarriesCorrectInfo() {
        // Given: 5 recent EMAIL jobs
        createRecentJobs("EMAIL", 5);

        // When / Then
        assertThatThrownBy(() -> rateLimitService.checkRateLimit("EMAIL"))
                .isInstanceOfSatisfying(RateLimitExceededException.class, e -> {
                    assertThat(e.getJobType()).isEqualTo("EMAIL");
                    assertThat(e.getLimit()).isEqualTo(5L);
                    assertThat(e.getWindowSeconds()).isEqualTo(60L);
                });
    }

    @Test
    void testGetLimitForReturnsConfiguredValue() {
        // When
        long limit = rateLimitService.getLimitFor("EMAIL");

        // Then: returns default (5 from test config, as no per-type override set in rules)
        assertThat(limit).isEqualTo(5L);
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    private void createRecentJobs(String type, int count) {
        for (int i = 0; i < count; i++) {
            jobRepository.save(Job.builder()
                    .type(type)
                    .payload(Map.of("i", i))
                    .status(JobStatus.PENDING)
                    .priority(5)
                    .maxAttempts(3)
                    .attemptCount(0)
                    .runAt(LocalDateTime.now())
                    .build());
        }
    }
}
