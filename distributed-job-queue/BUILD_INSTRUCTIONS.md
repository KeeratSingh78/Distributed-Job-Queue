# Build Instructions

## Phase 1: Basic Setup ✅ COMPLETED

The following has been implemented:

### Core Components
- ✅ Spring Boot 3.2 project structure
- ✅ PostgreSQL database schema with Flyway migrations
- ✅ Job entity with all fields (type, payload, status, priority, etc.)
- ✅ JobRepository with critical `SELECT FOR UPDATE SKIP LOCKED` query
- ✅ REST API for job submission and management
- ✅ Single-threaded worker with job pickup logic

### Database
- ✅ `jobs` table with indexes
- ✅ `dead_letter_jobs` table
- ✅ `workers` table for heartbeat tracking
- ✅ Flyway migrations (V1, V2, V3)

### Domain Layer
- ✅ Job entity with JSONB payload support
- ✅ JobStatus enum (PENDING, RUNNING, COMPLETED, FAILED, DEAD_LETTER)
- ✅ DeadLetterJob entity
- ✅ Worker entity

### Service Layer
- ✅ JobService - Create, read, list, cancel jobs
- ✅ RetryService - Exponential backoff + jitter calculation
- ✅ DeadLetterService - DLQ management and replay
- ✅ StatsService - Queue statistics

### API Layer
- ✅ JobController - POST /api/jobs, GET /api/jobs/:id, etc.
- ✅ DlqController - DLQ endpoints
- ✅ StatsController - Statistics and worker info

### Worker System
- ✅ JobWorker - Main worker with thread pool (5 threads)
- ✅ WorkerHeartbeat - Registers and updates heartbeat every 10s
- ✅ StaleJobSweeper - Reclaims jobs from dead workers
- ✅ 4 Job Handlers:
  - EmailJobHandler (5% failure rate)
  - ImageProcessingJobHandler (2-3s processing)
  - ReportGenerationJobHandler (high priority)
  - DataSyncJobHandler

### Observability
- ✅ Micrometer metrics integration
- ✅ Prometheus endpoint at /actuator/prometheus
- ✅ MetricsConfig with gauges for queue depth, active workers
- ✅ Counters for jobs enqueued, completed, failed, DLQ

### Docker & Deployment
- ✅ Dockerfile (multi-stage build)
- ✅ docker-compose.yml with:
  - PostgreSQL
  - API server
  - 2 Worker nodes
  - Prometheus
  - Grafana
- ✅ prometheus.yml configuration

### Testing
- ✅ Integration test with Testcontainers
- ✅ k6 load test script
- ✅ Test configurations

### Documentation
- ✅ Comprehensive README.md
- ✅ QUICKSTART.md with examples
- ✅ API documentation
- ✅ Architecture diagrams

## Next Steps (Phase 2-5)

### Phase 2: Enhanced Concurrency & Reliability ✅ COMPLETED
- ✅ Test with 5 workers simultaneously (docker-compose updated)
- ✅ Load test with k6 to measure throughput (phase2-concurrency-test.js)
- ✅ Add more integration tests for concurrency (ConcurrencyIntegrationTest with 6 scenarios)
- ✅ Implement graceful shutdown improvements (JobWorker enhanced with active job tracking)
- ✅ Added GracefulShutdownTest
- ✅ Enhanced JobRepository with new query methods
- ✅ Created comprehensive PHASE2_TESTING.md guide

### Phase 3: Advanced Features ✅ COMPLETED
- ✅ Recurring jobs with cron scheduling (`RecurringJobService`, `RecurringJobScheduler`, `/api/recurring-jobs`)
- ✅ Job dependencies (parent/child with BLOCKED status, `JobDependencyService`)
- ✅ Priority aging anti-starvation (`PriorityAgingService`, bulk UPDATE every 5min)
- ✅ Rate limiting per job type (DB sliding window, HTTP 429, `RateLimitService`)
- ✅ 23 new integration tests (RecurringJobIntegrationTest, JobDependencyTest, PriorityAgingTest, RateLimitTest)
- ✅ Phase 3 documented in PHASE3_COMPLETE.md

### Phase 4: Production Observability
- [ ] Create Grafana dashboards JSON
- [ ] Add structured JSON logging with MDC
- [ ] CloudWatch integration for AWS
- [ ] Alert rules for DLQ threshold

### Phase 5: AWS Deployment
- [ ] Push Docker image to ECR
- [ ] Create ECS task definitions
- [ ] Set up RDS PostgreSQL
- [ ] Configure ECS Fargate services
- [ ] Implement auto-scaling based on queue depth
- [ ] Set up Application Load Balancer

## How to Build & Run

### Prerequisites
- Java 21
- Docker & Docker Compose
- Maven 3.8+

### Quick Start

```bash
# 1. Navigate to project directory
cd distributed-job-queue

# 2. Start everything with Docker Compose
docker-compose up -d

# 3. Wait 30 seconds for services to initialize

# 4. Test the API
curl http://localhost:8080/actuator/health

# 5. Submit a test job
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "type": "EMAIL",
    "payload": {"to": "test@example.com", "subject": "Hello"},
    "priority": 5
  }'

# 6. Check stats
curl http://localhost:8080/api/stats
```

### Local Development

```bash
# Terminal 1: Start PostgreSQL
docker run -d -p 5432:5432 \
  -e POSTGRES_USER=admin \
  -e POSTGRES_PASSWORD=password \
  -e POSTGRES_DB=jobqueue \
  postgres:15

# Terminal 2: Start API (on Windows)
mvnw.cmd spring-boot:run

# Terminal 3: Start Worker
set WORKER_MODE=true
set WORKER_ID=worker-1
mvnw.cmd spring-boot:run
```

### Running Tests

```bash
# Unit + Integration tests
mvnw.cmd test

# With coverage
mvnw.cmd verify

# Load test (requires k6)
k6 run k6/load-test.js
```

### Building Docker Image

```bash
docker build -t job-queue:latest .
```

## Project Structure

```
distributed-job-queue/
├── src/
│   ├── main/
│   │   ├── java/com/keerat/jobqueue/
│   │   │   ├── JobQueueApplication.java
│   │   │   ├── api/
│   │   │   │   ├── JobController.java
│   │   │   │   ├── DlqController.java
│   │   │   │   ├── StatsController.java
│   │   │   │   └── dto/
│   │   │   ├── domain/
│   │   │   │   ├── Job.java
│   │   │   │   ├── JobStatus.java
│   │   │   │   ├── DeadLetterJob.java
│   │   │   │   └── Worker.java
│   │   │   ├── repository/
│   │   │   │   ├── JobRepository.java
│   │   │   │   ├── DeadLetterJobRepository.java
│   │   │   │   └── WorkerRepository.java
│   │   │   ├── service/
│   │   │   │   ├── JobService.java
│   │   │   │   ├── RetryService.java
│   │   │   │   ├── DeadLetterService.java
│   │   │   │   └── StatsService.java
│   │   │   ├── worker/
│   │   │   │   ├── JobWorker.java
│   │   │   │   ├── WorkerHeartbeat.java
│   │   │   │   ├── StaleJobSweeper.java
│   │   │   │   └── handlers/
│   │   │   │       ├── JobHandler.java
│   │   │   │       ├── EmailJobHandler.java
│   │   │   │       ├── ImageProcessingJobHandler.java
│   │   │   │       ├── ReportGenerationJobHandler.java
│   │   │   │       └── DataSyncJobHandler.java
│   │   │   └── config/
│   │   │       └── MetricsConfig.java
│   │   └── resources/
│   │       ├── application.yml
│   │       ├── application-docker.yml
│   │       └── db/migration/
│   │           ├── V1__create_jobs_table.sql
│   │           ├── V2__create_dead_letter_table.sql
│   │           └── V3__create_workers_table.sql
│   └── test/
│       ├── java/com/keerat/jobqueue/
│       │   └── JobWorkerIntegrationTest.java
│       └── resources/
│           └── application-test.yml
├── docker-compose.yml
├── Dockerfile
├── prometheus.yml
├── pom.xml
├── README.md
├── QUICKSTART.md
└── BUILD_INSTRUCTIONS.md
```

## Key Features Implemented

### 1. Atomic Job Pickup
The most critical query prevents race conditions:
```sql
SELECT * FROM jobs 
WHERE status = 'PENDING' AND run_at <= NOW() 
ORDER BY priority DESC, created_at ASC 
LIMIT 1 
FOR UPDATE SKIP LOCKED;
```

### 2. Retry with Exponential Backoff
```java
delay = baseDelay * Math.pow(2, attemptCount - 1) + random(0, maxJitter)
```

### 3. Worker Heartbeat & Recovery
- Workers update heartbeat every 10 seconds
- Sweeper checks every 30 seconds
- Jobs from dead workers automatically reclaimed

### 4. Observability
- Prometheus metrics at `/actuator/prometheus`
- Grafana dashboards
- Queue depth, throughput, failure rate tracking

## Troubleshooting

### Database Connection Issues
```bash
# Check if PostgreSQL is running
docker ps | grep postgres

# View logs
docker logs jobqueue-postgres
```

### Workers Not Processing Jobs
```bash
# Check worker logs
docker logs jobqueue-worker-1

# Verify worker registration
curl http://localhost:8080/api/workers
```

### Port Conflicts
Edit `docker-compose.yml` to change ports if 8080, 5432, 9090, or 3000 are in use.

## Performance Benchmarks

Target performance (to be measured):
- **Throughput**: 1000+ jobs/min with 2-3 workers
- **Latency**: P95 < 200ms for job pickup to completion
- **Concurrency**: 5+ workers processing 50+ concurrent jobs

Run load tests to measure actual performance:
```bash
k6 run k6/load-test.js
```

## Contact & Support

**Author**: Keerat Singh  
**GitHub**: https://github.com/KeeratSingh78/Distributed-Job-Queue  
**Purpose**: Backend Engineering Portfolio Project

For issues or questions, please open a GitHub issue.
