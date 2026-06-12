package com.keerat.jobqueue;

import com.keerat.jobqueue.api.dto.CreateJobRequest;
import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.service.JobService;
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
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class ConcurrencyIntegrationTest {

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
        registry.add("worker.enabled", () -> "false");
    }

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobService jobService;

    @BeforeEach
    void setUp() {
        jobRepository.deleteAll();
    }

    @Test
    void testMultipleWorkersNoJobDuplication() throws InterruptedException, ExecutionException {
        // Given - Create 20 jobs
        int jobCount = 20;
        List<Job> createdJobs = IntStream.range(0, jobCount)
                .mapToObj(i -> createJob("EMAIL", 5))
                .toList();
        jobRepository.saveAll(createdJobs);

        // When - Simulate 5 workers picking up jobs concurrently
        int workerCount = 5;
        ExecutorService executorService = Executors.newFixedThreadPool(workerCount);
        Set<UUID> pickedJobIds = ConcurrentHashMap.newKeySet();

        List<Callable<Void>> workers = IntStream.range(0, workerCount)
                .mapToObj(workerId -> (Callable<Void>) () -> {
                    String workerName = "worker-" + workerId;
                    // Each worker tries to pick up multiple jobs
                    for (int i = 0; i < jobCount; i++) {
                        Optional<Job> job = jobRepository.findNextPendingJob(LocalDateTime.now());
                        if (job.isPresent()) {
                            Job pickedJob = job.get();
                            // Mark job as running
                            pickedJob.setStatus(JobStatus.RUNNING);
                            pickedJob.setWorkerId(workerName);
                            jobRepository.save(pickedJob);
                            
                            boolean added = pickedJobIds.add(pickedJob.getId());
                            assertThat(added)
                                .withFailMessage("Job %s was picked by multiple workers!", pickedJob.getId())
                                .isTrue();
                            
                            // Simulate processing
                            Thread.sleep(10);
                            
                            // Mark as completed
                            pickedJob.setStatus(JobStatus.COMPLETED);
                            jobRepository.save(pickedJob);
                        }
                    }
                    return null;
                })
                .toList();

        // Execute all workers
        List<Future<Void>> futures = executorService.invokeAll(workers);
        
        // Wait for completion
        for (Future<Void> future : futures) {
            future.get();
        }
        executorService.shutdown();

        // Then - Verify all jobs processed exactly once
        assertThat(pickedJobIds).hasSize(jobCount);
        long completedCount = jobRepository.findAll().stream()
                .filter(j -> j.getStatus() == JobStatus.COMPLETED)
                .count();
        assertThat(completedCount).isEqualTo(jobCount);
    }

    @Test
    void testHighConcurrencyJobCreation() throws InterruptedException {
        // Given - 10 concurrent clients submitting jobs
        int clientCount = 10;
        int jobsPerClient = 10;
        ExecutorService executorService = Executors.newFixedThreadPool(clientCount);
        CountDownLatch latch = new CountDownLatch(clientCount);

        // When - Submit jobs concurrently
        for (int i = 0; i < clientCount; i++) {
            final int clientId = i;
            executorService.submit(() -> {
                try {
                    for (int j = 0; j < jobsPerClient; j++) {
                        Map<String, Object> payload = Map.of(
                                "clientId", clientId,
                                "jobNumber", j,
                                "to", "user" + clientId + "@example.com"
                        );
                        CreateJobRequest request = CreateJobRequest.builder()
                                .type("EMAIL")
                                .payload(payload)
                                .priority(5)
                                .maxAttempts(3)
                                .build();
                        jobService.createJob(request);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        // Wait for all submissions
        boolean completed = latch.await(30, TimeUnit.SECONDS);
        executorService.shutdown();

        // Then - Verify all jobs created
        assertThat(completed).isTrue();
        long totalJobs = jobRepository.count();
        assertThat(totalJobs).isEqualTo(clientCount * jobsPerClient);
    }

    @Test
    void testPriorityOrderingUnderConcurrency() throws InterruptedException, ExecutionException {
        // Given - Create jobs with mixed priorities
        List<Job> jobs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            jobs.add(createJob("LOW_PRIORITY", 3));
            jobs.add(createJob("HIGH_PRIORITY", 8));
            jobs.add(createJob("MEDIUM_PRIORITY", 5));
        }
        jobRepository.saveAll(jobs);

        // When - 3 workers pick up jobs concurrently
        ExecutorService executorService = Executors.newFixedThreadPool(3);
        List<Integer> processingOrder = new CopyOnWriteArrayList<>();

        List<Callable<Void>> workers = IntStream.range(0, 3)
                .mapToObj(workerId -> (Callable<Void>) () -> {
                    for (int i = 0; i < 15; i++) {
                        Optional<Job> job = jobRepository.findNextPendingJob(LocalDateTime.now());
                        if (job.isPresent()) {
                            Job pickedJob = job.get();
                            processingOrder.add(pickedJob.getPriority());
                            
                            pickedJob.setStatus(JobStatus.RUNNING);
                            pickedJob.setWorkerId("worker-" + workerId);
                            jobRepository.save(pickedJob);
                            
                            Thread.sleep(10);
                            
                            pickedJob.setStatus(JobStatus.COMPLETED);
                            jobRepository.save(pickedJob);
                        }
                    }
                    return null;
                })
                .toList();

        List<Future<Void>> futures = executorService.invokeAll(workers);
        for (Future<Void> future : futures) {
            future.get();
        }
        executorService.shutdown();

        // Then - High priority jobs should be processed first
        List<Integer> firstFive = processingOrder.subList(0, Math.min(5, processingOrder.size()));
        double avgPriorityFirst = firstFive.stream().mapToInt(Integer::intValue).average().orElse(0);
        
        List<Integer> lastFive = processingOrder.subList(
                Math.max(0, processingOrder.size() - 5), 
                processingOrder.size()
        );
        double avgPriorityLast = lastFive.stream().mapToInt(Integer::intValue).average().orElse(0);
        
        // First jobs should have higher average priority
        assertThat(avgPriorityFirst).isGreaterThan(avgPriorityLast);
    }

    @Test
    void testRaceConditionOnJobStatus() throws InterruptedException {
        // Given - Create a single job
        Job job = createJob("EMAIL", 5);
        Job savedJob = jobRepository.save(job);

        // When - Multiple workers try to pick up the same job
        int workerCount = 10;
        ExecutorService executorService = Executors.newFixedThreadPool(workerCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(workerCount);
        List<Optional<Job>> results = new CopyOnWriteArrayList<>();

        for (int i = 0; i < workerCount; i++) {
            executorService.submit(() -> {
                try {
                    startLatch.await(); // All workers start at the same time
                    Optional<Job> picked = jobRepository.findNextPendingJob(LocalDateTime.now());
                    results.add(picked);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        // Start all workers simultaneously
        startLatch.countDown();
        boolean completed = doneLatch.await(10, TimeUnit.SECONDS);
        executorService.shutdown();

        // Then - Only one worker should have picked the job
        assertThat(completed).isTrue();
        long pickedCount = results.stream().filter(Optional::isPresent).count();
        assertThat(pickedCount).isEqualTo(1);
    }

    @Test
    void testConcurrentJobStatusUpdates() throws InterruptedException, ExecutionException {
        // Given - Create jobs assigned to different workers
        List<Job> jobs = IntStream.range(0, 5)
                .mapToObj(i -> {
                    Job job = createJob("EMAIL", 5);
                    job.setStatus(JobStatus.RUNNING);
                    job.setWorkerId("worker-" + i);
                    return job;
                })
                .toList();
        jobRepository.saveAll(jobs);

        // When - Workers update their jobs concurrently
        ExecutorService executorService = Executors.newFixedThreadPool(5);
        List<Callable<Void>> updates = jobs.stream()
                .map(job -> (Callable<Void>) () -> {
                    Job toUpdate = jobRepository.findById(job.getId()).orElseThrow();
                    toUpdate.setAttemptCount(toUpdate.getAttemptCount() + 1);
                    toUpdate.setStatus(JobStatus.COMPLETED);
                    jobRepository.save(toUpdate);
                    return null;
                })
                .toList();

        List<Future<Void>> futures = executorService.invokeAll(updates);
        for (Future<Void> future : futures) {
            future.get();
        }
        executorService.shutdown();

        // Then - All updates should be persisted
        List<Job> updatedJobs = jobRepository.findAll();
        assertThat(updatedJobs).allMatch(j -> j.getStatus() == JobStatus.COMPLETED);
        assertThat(updatedJobs).allMatch(j -> j.getAttemptCount() == 1);
    }

    @Test
    void testStressTestJobPickup() throws InterruptedException {
        // Given - Many jobs and many workers
        int jobCount = 100;
        int workerCount = 10;
        
        List<Job> jobs = IntStream.range(0, jobCount)
                .mapToObj(i -> createJob("EMAIL", i % 10))
                .toList();
        jobRepository.saveAll(jobs);

        // When - Workers aggressively pick up jobs
        ExecutorService executorService = Executors.newFixedThreadPool(workerCount);
        CountDownLatch latch = new CountDownLatch(workerCount);
        Set<UUID> processedJobs = ConcurrentHashMap.newKeySet();

        for (int i = 0; i < workerCount; i++) {
            final int workerId = i;
            executorService.submit(() -> {
                try {
                    while (true) {
                        Optional<Job> job = jobRepository.findNextPendingJob(LocalDateTime.now());
                        if (job.isEmpty()) {
                            break;
                        }
                        
                        Job pickedJob = job.get();
                        pickedJob.setStatus(JobStatus.RUNNING);
                        pickedJob.setWorkerId("worker-" + workerId);
                        jobRepository.save(pickedJob);
                        
                        processedJobs.add(pickedJob.getId());
                        
                        // Simulate quick processing
                        Thread.sleep(5);
                        
                        pickedJob.setStatus(JobStatus.COMPLETED);
                        jobRepository.save(pickedJob);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }

        boolean completed = latch.await(60, TimeUnit.SECONDS);
        executorService.shutdown();

        // Then - All jobs processed exactly once
        assertThat(completed).isTrue();
        assertThat(processedJobs).hasSize(jobCount);
        
        long completedCount = jobRepository.findAll().stream()
                .filter(j -> j.getStatus() == JobStatus.COMPLETED)
                .count();
        assertThat(completedCount).isEqualTo(jobCount);
    }

    private Job createJob(String type, int priority) {
        return Job.builder()
                .type(type)
                .payload(Map.of("data", "test"))
                .status(JobStatus.PENDING)
                .priority(priority)
                .maxAttempts(3)
                .attemptCount(0)
                .runAt(LocalDateTime.now())
                .build();
    }
}
