package com.keerat.jobqueue;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static java.util.concurrent.TimeUnit.SECONDS;

@SpringBootTest
@Testcontainers
class JobWorkerIntegrationTest {
    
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
        registry.add("worker.enabled", () -> "false"); // Disable worker for this test
    }
    
    @Autowired
    private JobRepository jobRepository;
    
    @Test
    void testJobCreation() {
        // Given
        Map<String, Object> payload = new HashMap<>();
        payload.put("to", "test@example.com");
        payload.put("subject", "Test");
        
        Job job = Job.builder()
                .type("EMAIL")
                .payload(payload)
                .status(JobStatus.PENDING)
                .priority(5)
                .maxAttempts(3)
                .attemptCount(0)
                .runAt(LocalDateTime.now())
                .build();
        
        // When
        Job savedJob = jobRepository.save(job);
        
        // Then
        assertThat(savedJob.getId()).isNotNull();
        assertThat(savedJob.getStatus()).isEqualTo(JobStatus.PENDING);
        assertThat(savedJob.getType()).isEqualTo("EMAIL");
    }
    
    @Test
    void testJobPickupWithSkipLocked() throws InterruptedException {
        // Given - Create a job
        Job job = Job.builder()
                .type("EMAIL")
                .payload(Map.of("to", "test@example.com"))
                .status(JobStatus.PENDING)
                .priority(5)
                .maxAttempts(3)
                .runAt(LocalDateTime.now())
                .build();
        
        Job savedJob = jobRepository.save(job);
        
        // When - Try to pick it up
        Optional<Job> pickedJob = jobRepository.findNextPendingJob(LocalDateTime.now());
        
        // Then
        assertThat(pickedJob).isPresent();
        assertThat(pickedJob.get().getId()).isEqualTo(savedJob.getId());
    }
    
    @Test
    void testJobStatusTransitions() {
        // Given
        Job job = Job.builder()
                .type("EMAIL")
                .payload(Map.of("to", "test@example.com"))
                .status(JobStatus.PENDING)
                .priority(5)
                .maxAttempts(3)
                .runAt(LocalDateTime.now())
                .build();
        
        Job savedJob = jobRepository.save(job);
        
        // When - Update to RUNNING
        savedJob.setStatus(JobStatus.RUNNING);
        savedJob.setWorkerId("test-worker");
        jobRepository.save(savedJob);
        
        // Then
        Job runningJob = jobRepository.findById(savedJob.getId()).orElseThrow();
        assertThat(runningJob.getStatus()).isEqualTo(JobStatus.RUNNING);
        assertThat(runningJob.getWorkerId()).isEqualTo("test-worker");
        
        // When - Update to COMPLETED
        runningJob.setStatus(JobStatus.COMPLETED);
        jobRepository.save(runningJob);
        
        // Then
        Job completedJob = jobRepository.findById(savedJob.getId()).orElseThrow();
        assertThat(completedJob.getStatus()).isEqualTo(JobStatus.COMPLETED);
    }
    
    @Test
    void testJobPriorityOrdering() {
        // Given - Create jobs with different priorities
        Job lowPriority = createJob("LOW", 3);
        Job highPriority = createJob("HIGH", 8);
        Job mediumPriority = createJob("MEDIUM", 5);
        
        jobRepository.save(lowPriority);
        jobRepository.save(mediumPriority);
        jobRepository.save(highPriority);
        
        // When - Pick up next job
        Optional<Job> firstJob = jobRepository.findNextPendingJob(LocalDateTime.now());
        
        // Then - Should pick high priority first
        assertThat(firstJob).isPresent();
        assertThat(firstJob.get().getPriority()).isEqualTo(8);
    }
    
    private Job createJob(String type, int priority) {
        return Job.builder()
                .type(type)
                .payload(Map.of("data", "test"))
                .status(JobStatus.PENDING)
                .priority(priority)
                .maxAttempts(3)
                .runAt(LocalDateTime.now())
                .build();
    }
}
