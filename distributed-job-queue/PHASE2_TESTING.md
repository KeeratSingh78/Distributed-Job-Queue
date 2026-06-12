# Phase 2: Enhanced Concurrency & Reliability Testing Guide

## Overview

Phase 2 focuses on validating the system's ability to handle high concurrency, multiple workers, and graceful shutdown scenarios. This document provides comprehensive testing instructions.

## What's New in Phase 2

### Enhanced Features
- ✅ Graceful shutdown with job completion tracking
- ✅ Active job count monitoring during shutdown
- ✅ Automatic job reset on worker shutdown
- ✅ Enhanced concurrency tests (6 test scenarios)
- ✅ 5 worker configuration in docker-compose
- ✅ Advanced k6 load test with multiple scenarios

### Test Coverage
1. Multiple workers with no job duplication
2. High concurrency job creation
3. Priority ordering under concurrent load
4. Race condition prevention
5. Concurrent job status updates
6. Stress test with 100 jobs and 10 workers
7. Graceful shutdown behavior

## Prerequisites

- Docker & Docker Compose
- Java 21
- Maven 3.8+
- k6 (for load testing): https://k6.io/docs/getting-started/installation/

## Quick Start

### 1. Run Integration Tests

Test the concurrency features with JUnit tests:

```bash
# Run all tests including new concurrency tests
./mvnw test

# Run only concurrency tests
./mvnw test -Dtest=ConcurrencyIntegrationTest

# Run graceful shutdown tests
./mvnw test -Dtest=GracefulShutdownTest
```

Expected output:
- All tests should pass
- No job duplication errors
- Priority ordering maintained
- Race conditions prevented

### 2. Start with 5 Workers

```bash
# Start the full stack with 5 workers
docker-compose up -d

# Wait for services to start (30 seconds)
sleep 30

# Verify all workers are running
docker ps | grep worker

# Check worker registration
curl http://localhost:8080/api/workers
```

Expected: 5 workers registered and active

### 3. Manual Concurrency Testing

Submit 100 jobs and verify processing:

```bash
# Submit 100 jobs
for i in {1..100}; do
  curl -X POST http://localhost:8080/api/jobs \
    -H "Content-Type: application/json" \
    -d "{\"type\":\"EMAIL\",\"payload\":{\"to\":\"user$i@example.com\"},\"priority\":5}" \
    --silent > /dev/null &
done

# Wait for completion
sleep 10

# Check stats - all jobs should be completed
curl http://localhost:8080/api/stats
```

Expected output:
```json
{
  "pending": 0,
  "running": 0,
  "completed": 100,
  "failed": 0,
  "deadLetter": 0,
  "activeWorkers": 5
}
```

### 4. Priority Testing

Submit mixed priority jobs and verify high priority processed first:

```bash
# Submit 10 low priority jobs
for i in {1..10}; do
  curl -X POST http://localhost:8080/api/jobs \
    -H "Content-Type: application/json" \
    -d '{"type":"DATA_SYNC","payload":{"source":"api"},"priority":2}' \
    --silent &
done

# Submit 5 high priority jobs
for i in {1..5}; do
  curl -X POST http://localhost:8080/api/jobs \
    -H "Content-Type: application/json" \
    -d '{"type":"REPORT_GENERATION","payload":{"reportType":"urgent"},"priority":9}' \
    --silent &
done

# Watch logs - high priority should be picked first
docker logs -f jobqueue-worker-1 | head -20
```

### 5. K6 Load Testing

Run the comprehensive Phase 2 load test:

```bash
# Install k6 (if not already installed)
# macOS: brew install k6
# Windows: choco install k6
# Linux: See https://k6.io/docs/getting-started/installation/

# Run Phase 2 load test
k6 run k6/phase2-concurrency-test.js

# Or run with custom configuration
k6 run k6/phase2-concurrency-test.js --out json=results.json
```

This test runs 4 concurrent scenarios:
1. **Burst load**: 100 jobs/sec for 30 seconds
2. **Sustained load**: 50 concurrent users for 2 minutes
3. **Priority test**: Mixed priority jobs
4. **Monitor**: Real-time stats monitoring

Expected results:
- P95 latency < 1000ms
- P99 latency < 2000ms
- Error rate < 5%
- At least 500 jobs completed

### 6. Worker Failure Testing

Test job recovery when workers fail:

```bash
# Submit long-running jobs
for i in {1..10}; do
  curl -X POST http://localhost:8080/api/jobs \
    -H "Content-Type: application/json" \
    -d '{"type":"IMAGE_PROCESSING","payload":{"imageId":"img-'$i'"}}' \
    --silent &
done

# Kill 2 workers
docker stop jobqueue-worker-1 jobqueue-worker-2

# Check stats immediately
curl http://localhost:8080/api/stats

# Wait for sweeper to reclaim jobs (30 seconds)
sleep 35

# Check stats again - jobs should be reclaimed
curl http://localhost:8080/api/stats

# Restart workers
docker start jobqueue-worker-1 jobqueue-worker-2

# Verify jobs complete
sleep 10
curl http://localhost:8080/api/stats
```

### 7. Graceful Shutdown Testing

Test that workers finish active jobs before shutting down:

```bash
# Submit jobs with different processing times
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{"type":"IMAGE_PROCESSING","payload":{"imageId":"test"}}'

# Immediately request shutdown
docker stop jobqueue-worker-3

# Check logs - should see graceful shutdown messages
docker logs jobqueue-worker-3 | tail -20
```

Expected log output:
```
Shutting down JobWorker: workerId=worker-3
Waiting for X active jobs to complete
Still waiting for X active jobs...
Reset 0 jobs to PENDING on graceful shutdown
JobWorker shutdown complete: workerId=worker-3
```

## Performance Benchmarks

Target metrics for Phase 2:

### Throughput
- **5 workers**: 1500+ jobs/min
- **Single worker**: 300+ jobs/min
- **Burst capacity**: 100+ jobs/sec sustained

### Latency
- **EMAIL jobs**: P95 < 200ms
- **IMAGE_PROCESSING**: P95 < 3.5s
- **API response time**: P95 < 100ms

### Reliability
- **No job duplication**: 0 duplicates in 1000 concurrent job test
- **Priority adherence**: High priority jobs in first 20% of processing
- **Error rate**: < 5% (mostly from intentional EMAIL handler failures)
- **Recovery time**: Jobs from dead workers reclaimed within 35s

## Monitoring During Tests

### Watch all worker logs
```bash
docker-compose logs -f worker-1 worker-2 worker-3 worker-4 worker-5
```

### Monitor queue stats
```bash
watch -n 2 'curl -s http://localhost:8080/api/stats'
```

### Check Prometheus metrics
```bash
# Open in browser
open http://localhost:9090

# Query examples:
rate(jobs_completed_total[1m])
jobs_queue_depth
workers_active_count
histogram_quantile(0.95, jobs_processing_duration_seconds_bucket)
```

### View Grafana dashboards
```bash
# Open in browser
open http://localhost:3000
# Login: admin / admin

# Add Prometheus datasource: http://prometheus:9090
```

## Test Scenarios

### Scenario 1: No Duplicate Processing
**Goal**: Verify SKIP LOCKED prevents race conditions

```bash
./mvnw test -Dtest=ConcurrencyIntegrationTest#testMultipleWorkersNoJobDuplication
```

**Pass criteria**: All 20 jobs processed exactly once by 5 concurrent workers

### Scenario 2: High Concurrency Creation
**Goal**: Verify system handles concurrent job submissions

```bash
./mvnw test -Dtest=ConcurrencyIntegrationTest#testHighConcurrencyJobCreation
```

**Pass criteria**: 100 jobs created by 10 concurrent clients without errors

### Scenario 3: Priority Under Load
**Goal**: Verify priority scheduling with concurrent workers

```bash
./mvnw test -Dtest=ConcurrencyIntegrationTest#testPriorityOrderingUnderConcurrency
```

**Pass criteria**: Higher priority jobs processed first on average

### Scenario 4: Race Condition Test
**Goal**: Verify only one worker picks up a single job

```bash
./mvnw test -Dtest=ConcurrencyIntegrationTest#testRaceConditionOnJobStatus
```

**Pass criteria**: 10 workers competing for 1 job, only 1 succeeds

### Scenario 5: Stress Test
**Goal**: Verify system handles 100 jobs with 10 aggressive workers

```bash
./mvnw test -Dtest=ConcurrencyIntegrationTest#testStressTestJobPickup
```

**Pass criteria**: All 100 jobs processed exactly once, no duplicates

## Troubleshooting

### Issue: Tests fail with connection timeout
**Solution**: Increase Testcontainers timeout or system resources

```yaml
# In test, add:
postgres.withStartupTimeout(Duration.ofMinutes(2));
```

### Issue: Jobs not processing
**Solution**: Check worker logs and database connections

```bash
docker logs jobqueue-worker-1
docker exec -it jobqueue-postgres psql -U admin -d jobqueue -c "SELECT * FROM workers;"
```

### Issue: High error rate in k6 tests
**Solution**: Reduce load or increase worker count

```javascript
// In k6 test, reduce:
rate: 50, // Instead of 100
vus: 25,  // Instead of 50
```

### Issue: Graceful shutdown not completing
**Solution**: Check for long-running jobs

```bash
# Check running jobs
docker exec -it jobqueue-postgres psql -U admin -d jobqueue \
  -c "SELECT id, type, worker_id, updated_at FROM jobs WHERE status = 'RUNNING';"
```

## Success Criteria

Phase 2 is considered complete when:

- ✅ All integration tests pass (ConcurrencyIntegrationTest, GracefulShutdownTest)
- ✅ k6 load test meets all thresholds (P95 < 1s, error rate < 5%)
- ✅ 5 workers can process 1000 jobs with zero duplicates
- ✅ Priority ordering maintained under high concurrency
- ✅ Workers gracefully shutdown and reset jobs
- ✅ Dead worker jobs recovered within 35 seconds
- ✅ System achieves 1500+ jobs/min with 5 workers

## Next Steps

After completing Phase 2, proceed to Phase 3: Advanced Features
- Recurring jobs with cron expressions
- Job dependencies (parent/child)
- Job priority aging
- Rate limiting per job type

## Results Documentation

Document your test results:

```bash
# Save k6 results
k6 run k6/phase2-concurrency-test.js --out json=phase2-results.json

# Save test output
./mvnw test > phase2-test-output.txt

# Save benchmark stats
curl http://localhost:8080/api/stats > phase2-final-stats.json
```

Upload these results to demonstrate Phase 2 completion.
