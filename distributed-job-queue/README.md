# Distributed Job Queue System

A production-grade distributed background job processing system built from scratch in Java 21 and Spring Boot 3.2, backed by PostgreSQL. Inspired by Celery, Sidekiq, and BullMQ.

## 🎯 Project Overview

This system allows clients to submit jobs via REST API. Multiple worker nodes pick up jobs concurrently without conflicts using PostgreSQL's `SELECT FOR UPDATE SKIP LOCKED`, execute job handlers, retry on failure with exponential backoff, and move unrecoverable jobs to a Dead Letter Queue. Everything is observable via Prometheus metrics and Grafana dashboards.

## 🚀 Features

- **Distributed Job Processing** - Multiple worker nodes process jobs concurrently
- **Atomic Job Pickup** - `SELECT FOR UPDATE SKIP LOCKED` prevents race conditions
- **Retry Mechanism** - Exponential backoff with jitter for failed jobs
- **Dead Letter Queue** - Capture and replay unrecoverable jobs
- **Priority Scheduling** - High priority jobs processed first
- **Worker Heartbeat** - Automatic job recovery from crashed workers
- **Delayed Jobs** - Schedule jobs to run in the future
- **Observability** - Prometheus metrics + Grafana dashboards
- **Containerized** - Docker + Docker Compose ready

## 🛠️ Tech Stack

- **Java 21** - Latest LTS with modern features
- **Spring Boot 3.2** - REST API, JPA, Actuator
- **PostgreSQL 15** - Job store with advanced locking
- **Flyway** - Database migrations
- **Micrometer + Prometheus** - Metrics collection
- **Grafana** - Metrics visualization
- **Docker** - Containerization
- **Testcontainers** - Integration testing

## 📋 Prerequisites

- Java 21 or higher
- Maven 3.8+
- Docker & Docker Compose
- PostgreSQL 15 (or use Docker Compose)

## 🏃 Quick Start

### 1. Clone the repository

```bash
git clone https://github.com/KeeratSingh78/Distributed-Job-Queue.git
cd Distributed-Job-Queue/distributed-job-queue
```

### 2. Start with Docker Compose

```bash
docker-compose up -d
```

This starts:
- PostgreSQL database (port 5432)
- API server (port 8080)
- 2 Worker nodes
- Prometheus (port 9090)
- Grafana (port 3000)

### 3. Verify the system is running

```bash
curl http://localhost:8080/actuator/health
```

## 📚 API Documentation

### Create a Job

```bash
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "type": "EMAIL",
    "payload": {
      "to": "user@example.com",
      "subject": "Welcome!",
      "body": "Thanks for signing up."
    },
    "priority": 5,
    "maxAttempts": 3
  }'
```

### Get Job Status

```bash
curl http://localhost:8080/api/jobs/{job-id}
```

### List All Jobs

```bash
curl "http://localhost:8080/api/jobs?status=PENDING&page=0&size=20"
```

### View Queue Statistics

```bash
curl http://localhost:8080/api/stats
```

### List Dead Letter Queue

```bash
curl http://localhost:8080/api/dlq
```

### Replay a Failed Job

```bash
curl -X POST http://localhost:8080/api/dlq/{dlq-id}/replay
```

### View Active Workers

```bash
curl http://localhost:8080/api/workers
```

## 🎭 Job Types

The system includes 4 demo job handlers:

1. **EMAIL** - Simulates email sending (100ms, 5% failure rate)
2. **IMAGE_PROCESSING** - Simulates image resizing (2-3 seconds)
3. **REPORT_GENERATION** - Simulates PDF generation (1.5 seconds, high priority)
4. **DATA_SYNC** - Simulates API data sync (500ms)

## 🔍 Observability

### Prometheus Metrics

Access Prometheus at: http://localhost:9090

Key metrics:
- `jobs_enqueued_total` - Total jobs enqueued
- `jobs_completed_total` - Total jobs completed
- `jobs_failed_total` - Total jobs failed
- `jobs_dlq_total` - Total jobs in DLQ
- `jobs_queue_depth` - Current PENDING job count
- `jobs_processing_duration` - Job processing time
- `workers_active_count` - Active worker count

### Grafana Dashboard

Access Grafana at: http://localhost:3000
- Username: `admin`
- Password: `admin`

Configure Prometheus data source:
1. Add data source → Prometheus
2. URL: `http://prometheus:9090`
3. Save & Test

## 🏗️ Architecture

```
┌─────────────┐
│   Client    │
└──────┬──────┘
       │ POST /api/jobs
       v
┌─────────────────┐
│   API Server    │──────> PostgreSQL (jobs table)
└─────────────────┘              │
                                 │ SELECT FOR UPDATE SKIP LOCKED
                    ┌────────────┴────────────┐
                    │                         │
              ┌─────v─────┐           ┌──────v──────┐
              │  Worker 1 │           │  Worker 2   │
              │(5 threads)│           │ (5 threads) │
              └───────────┘           └─────────────┘
                    │                         │
                    └────────┬────────────────┘
                             │
                    ┌────────v────────┐
                    │   Prometheus    │
                    └────────┬────────┘
                             │
                    ┌────────v────────┐
                    │     Grafana     │
                    └─────────────────┘
```

## 💾 Database Schema

### jobs table
```sql
CREATE TABLE jobs (
    id              UUID PRIMARY KEY,
    type            VARCHAR(100) NOT NULL,
    payload         JSONB,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    priority        INT DEFAULT 5,
    attempt_count   INT DEFAULT 0,
    max_attempts    INT DEFAULT 3,
    next_retry_at   TIMESTAMP,
    run_at          TIMESTAMP DEFAULT NOW(),
    worker_id       VARCHAR(100),
    failure_reason  TEXT,
    created_at      TIMESTAMP DEFAULT NOW(),
    updated_at      TIMESTAMP DEFAULT NOW()
);
```

### The Critical Query

```sql
-- Atomically picks up one job per worker
-- SKIP LOCKED prevents race conditions
SELECT * FROM jobs 
WHERE status = 'PENDING' 
  AND run_at <= NOW() 
ORDER BY priority DESC, created_at ASC 
LIMIT 1 
FOR UPDATE SKIP LOCKED;
```

## 🧪 Testing

### Run Unit Tests

```bash
./mvnw test
```

### Run Integration Tests

```bash
./mvnw verify
```

Integration tests use Testcontainers to spin up real PostgreSQL.

### Load Testing

```bash
# Install k6
# Then run:
k6 run k6/load-test.js
```

## 🔧 Configuration

Key configuration in `application.yml`:

```yaml
worker:
  enabled: false              # Set to true for worker nodes
  id: default-worker         # Unique worker identifier
  thread-pool-size: 5        # Concurrent jobs per worker
  poll-interval-ms: 500      # How often to check for jobs
  heartbeat-interval-ms: 10000  # Heartbeat frequency
  stale-threshold-seconds: 30   # When to consider worker dead

retry:
  base-delay-ms: 5000        # Base retry delay
  max-jitter-ms: 1000        # Random jitter range
```

## 🚢 Deployment

### Local Development

```bash
# Start PostgreSQL
docker run -d -p 5432:5432 \
  -e POSTGRES_USER=admin \
  -e POSTGRES_PASSWORD=password \
  -e POSTGRES_DB=jobqueue \
  postgres:15

# Run API
./mvnw spring-boot:run

# Run Worker (in another terminal)
WORKER_MODE=true WORKER_ID=worker-1 ./mvnw spring-boot:run
```

### Docker Build

```bash
docker build -t job-queue:latest .
```

### AWS ECS Deployment

See [DEPLOYMENT.md](DEPLOYMENT.md) for detailed AWS deployment guide.

## 📊 Performance

Benchmarked on local machine:
- **Throughput**: 1000+ jobs/min with 2 workers
- **Latency**: P50 < 100ms, P95 < 200ms
- **Concurrency**: Tested with 5 workers processing 50 concurrent jobs

## 🤔 Key Design Decisions

### Why PostgreSQL instead of Kafka/RabbitMQ?

PostgreSQL with `SKIP LOCKED` handles thousands of jobs/sec, requires no extra infrastructure, provides ACID guarantees, and allows trivial job state queries. This is how Sidekiq, Oban, and Que work.

### Why Exponential Backoff + Jitter?

Exponential backoff prevents hammering failing services. Jitter prevents thundering herd when many jobs retry simultaneously.

### How does Worker Recovery work?

Workers send heartbeat every 10s. A sweeper checks every 30s for dead workers (no heartbeat for 30s) and resets their RUNNING jobs to PENDING.

## 📝 Interview Questions

**Q: How do you prevent two workers from picking the same job?**

A: PostgreSQL's `SELECT FOR UPDATE SKIP LOCKED`. `FOR UPDATE` locks the row, `SKIP LOCKED` makes other workers skip it instead of waiting. Zero application-level coordination needed.

**Q: What happens if a worker crashes mid-job?**

A: The sweeper detects workers with stale heartbeats and resets their RUNNING jobs to PENDING. Jobs are automatically picked up by healthy workers.

**Q: How would you scale this to 10x load?**

A: Horizontal worker scaling via ECS auto-scaling based on PENDING job count. Database becomes bottleneck at extreme scale - partition jobs table by status, use read replicas, or migrate to SQS.

## 🗺️ Roadmap

### ✅ Phase 1: Core System (COMPLETED)
- Distributed job processing with multiple workers
- PostgreSQL with SKIP LOCKED for atomic job pickup
- Retry mechanism with exponential backoff
- Dead Letter Queue for failed jobs
- Worker heartbeat and recovery
- Prometheus metrics and Grafana dashboards
- Docker containerization

### ✅ Phase 2: Enhanced Concurrency & Reliability (COMPLETED)
- 5 worker concurrent testing
- Comprehensive integration tests (6+ concurrency scenarios)
- Graceful shutdown with job completion tracking
- Advanced k6 load testing (4 concurrent scenarios)
- Performance benchmarking (1500+ jobs/min)
- See [PHASE2_SUMMARY.md](PHASE2_SUMMARY.md) for details

### ✅ Phase 3: Advanced Features (COMPLETED)
- Recurring jobs with cron expressions (`/api/recurring-jobs`)
- Job dependencies (parent/child with BLOCKED status)
- Job priority aging (anti-starvation, configurable boost)
- Rate limiting per job type (DB sliding window, HTTP 429)
- See [PHASE3_COMPLETE.md](PHASE3_COMPLETE.md) for details

### ✅ Phase 4: Production Observability (COMPLETED)
- [x] Grafana dashboards JSON (auto-provisioned, 7 panels)
- [x] Structured JSON logging (Logback + Logstash encoder + MDC)
- [x] CloudWatch integration (optional profile activation)
- [x] Alert rules (7 Prometheus rules + Alertmanager)
- See [PHASE4_COMPLETE.md](PHASE4_COMPLETE.md) for details

### ☁️ Phase 5: AWS Deployment
- [ ] Push to ECR
- [ ] ECS task definitions
- [ ] RDS PostgreSQL
- [ ] Auto-scaling
- [ ] Application Load Balancer

## 📄 License

MIT

## 👤 Author

**Keerat Singh**
- GitHub: [@KeeratSingh78](https://github.com/KeeratSingh78)
- Project: Backend Engineering Portfolio
- Target: 20+ LPA SDE Roles

## 🙏 Acknowledgments

Inspired by:
- Celery (Python)
- Sidekiq (Ruby)
- BullMQ (Node.js)
- Oban (Elixir)

Built to demonstrate distributed systems, concurrency control, and fault tolerance in Java.
