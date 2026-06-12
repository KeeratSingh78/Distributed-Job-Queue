# Quick Start Guide

## 🚀 Getting Started in 5 Minutes

### Prerequisites Check

```bash
# Check Java version (need 21+)
java -version

# Check Docker
docker --version
docker-compose --version

# Check Maven
mvn --version
```

### Option 1: Docker Compose (Recommended)

**Start everything with one command:**

```bash
cd distributed-job-queue
docker-compose up -d
```

Wait 30 seconds for services to start, then verify:

```bash
# Check API health
curl http://localhost:8080/actuator/health

# Check stats
curl http://localhost:8080/api/stats

# Check workers
curl http://localhost:8080/api/workers
```

**Expected output:**
```json
{
  "pending": 0,
  "running": 0,
  "completed": 0,
  "failed": 0,
  "deadLetter": 0,
  "activeWorkers": 2,
  "timestamp": "2024-06-01T10:00:00"
}
```

### Option 2: Local Development

**Terminal 1 - Start PostgreSQL:**
```bash
docker run -d --name jobqueue-postgres \
  -p 5432:5432 \
  -e POSTGRES_USER=admin \
  -e POSTGRES_PASSWORD=password \
  -e POSTGRES_DB=jobqueue \
  postgres:15
```

**Terminal 2 - Start API:**
```bash
cd distributed-job-queue
./mvnw spring-boot:run
```

**Terminal 3 - Start Worker:**
```bash
cd distributed-job-queue
WORKER_MODE=true WORKER_ID=worker-1 ./mvnw spring-boot:run
```

## 📝 Testing the System

### 1. Submit a Simple Email Job

```bash
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "type": "EMAIL",
    "payload": {
      "to": "user@example.com",
      "subject": "Hello World",
      "body": "This is a test email"
    },
    "priority": 5,
    "maxAttempts": 3
  }'
```

**Response:**
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "type": "EMAIL",
  "status": "PENDING",
  "priority": 5,
  "attemptCount": 0,
  "maxAttempts": 3,
  "createdAt": "2024-06-01T10:00:00"
}
```

### 2. Check Job Status

```bash
# Replace {job-id} with the ID from above
curl http://localhost:8080/api/jobs/550e8400-e29b-41d4-a716-446655440000
```

### 3. Submit Multiple Jobs

```bash
# Email job
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{"type":"EMAIL","payload":{"to":"test1@example.com","subject":"Test 1"}}'

# Image processing (takes 2-3 seconds)
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{"type":"IMAGE_PROCESSING","payload":{"imageId":"img-123","width":800,"height":600,"format":"jpeg"}}'

# High priority report (processed first)
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{"type":"REPORT_GENERATION","payload":{"reportType":"monthly","userId":"user-1"},"priority":8}'
```

### 4. Watch Logs

**Docker Compose:**
```bash
# Watch API logs
docker logs -f jobqueue-api

# Watch Worker 1 logs
docker logs -f jobqueue-worker-1

# Watch all logs
docker-compose logs -f
```

**Local:**
```bash
# Logs appear in the terminal where you ran spring-boot:run
```

### 5. Check Metrics

```bash
# Prometheus metrics
curl http://localhost:8080/actuator/prometheus | grep jobs

# Queue stats
curl http://localhost:8080/api/stats

# Active workers
curl http://localhost:8080/api/workers

# Dead letter queue
curl http://localhost:8080/api/dlq
```

## 🎯 Testing Key Features

### Test 1: Concurrency (No Duplicate Processing)

Submit 10 jobs and verify each is processed exactly once:

```bash
for i in {1..10}; do
  curl -X POST http://localhost:8080/api/jobs \
    -H "Content-Type: application/json" \
    -d "{\"type\":\"EMAIL\",\"payload\":{\"to\":\"user$i@example.com\"}}"
done

# Wait a few seconds, then check completed count
curl http://localhost:8080/api/stats
```

### Test 2: Priority Scheduling

Submit low and high priority jobs:

```bash
# Low priority
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{"type":"DATA_SYNC","payload":{"source":"api"},"priority":2}'

# High priority (should be processed first)
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{"type":"REPORT_GENERATION","payload":{"reportType":"urgent"},"priority":9}'

# Watch logs - high priority job should be picked first
docker logs -f jobqueue-worker-1
```

### Test 3: Retry Mechanism

The EMAIL handler has a 5% random failure rate. Submit many jobs to trigger retries:

```bash
for i in {1..20}; do
  curl -X POST http://localhost:8080/api/jobs \
    -H "Content-Type: application/json" \
    -d '{"type":"EMAIL","payload":{"to":"test@example.com"},"maxAttempts":3}'
done

# Watch for retry messages in logs
docker logs -f jobqueue-worker-1 | grep -i retry
```

### Test 4: Worker Failure Recovery

Kill a worker and see jobs get reclaimed:

```bash
# List jobs
curl http://localhost:8080/api/stats

# Kill worker-1
docker stop jobqueue-worker-1

# Submit a long-running job
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{"type":"IMAGE_PROCESSING","payload":{"imageId":"img-test"}}'

# Wait 35 seconds (stale threshold is 30s)
sleep 35

# Check if job was reclaimed
curl http://localhost:8080/api/stats

# Restart worker
docker start jobqueue-worker-1
```

### Test 5: Delayed Jobs

Schedule a job to run in the future:

```bash
# Get timestamp 1 minute from now
FUTURE_TIME=$(date -u -d "+1 minute" '+%Y-%m-%dT%H:%M:%S')

curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d "{\"type\":\"EMAIL\",\"payload\":{\"to\":\"delayed@example.com\"},\"runAt\":\"${FUTURE_TIME}\"}"

# Job won't process until runAt time
```

## 📊 Monitoring

### Prometheus

Open http://localhost:9090

Try these queries:
- `jobs_enqueued_total` - Total jobs submitted
- `rate(jobs_completed_total[1m])` - Jobs/minute throughput
- `jobs_queue_depth` - Current queue size
- `jobs_processing_duration_seconds_sum / jobs_processing_duration_seconds_count` - Average processing time

### Grafana

1. Open http://localhost:3000
2. Login: `admin` / `admin`
3. Add Prometheus data source:
   - URL: `http://prometheus:9090`
   - Click "Save & Test"
4. Create dashboard with panels for:
   - Queue depth over time
   - Jobs completed per minute
   - Active workers count
   - P95 latency

## 🧪 Load Testing

Install k6, then run:

```bash
cd distributed-job-queue
k6 run k6/load-test.js
```

This simulates 50 concurrent users submitting jobs for 2 minutes.

## 🛑 Stopping

**Docker Compose:**
```bash
docker-compose down

# Remove volumes too
docker-compose down -v
```

**Local:**
```bash
# Ctrl+C in each terminal

# Stop PostgreSQL
docker stop jobqueue-postgres
docker rm jobqueue-postgres
```

## 🐛 Troubleshooting

### Port already in use

```bash
# Check what's using port 8080
lsof -i :8080

# Or change port
docker-compose down
# Edit docker-compose.yml to use different port
```

### Database connection failed

```bash
# Check PostgreSQL is running
docker ps | grep postgres

# Check logs
docker logs jobqueue-postgres

# Restart
docker-compose restart postgres
```

### Worker not picking up jobs

```bash
# Check worker logs
docker logs jobqueue-worker-1

# Verify worker is registered
curl http://localhost:8080/api/workers

# Check worker mode is enabled
docker inspect jobqueue-worker-1 | grep WORKER_MODE
```

### Jobs stuck in RUNNING

This means workers crashed. The sweeper will reclaim them after 30 seconds.

```bash
# Force sweep by restarting API
docker-compose restart api
```

## 📚 Next Steps

1. Read the full [README.md](README.md)
2. Explore the code in `src/main/java/com/keerat/jobqueue/`
3. Try the integration tests: `./mvnw test`
4. Review the [architecture documentation](README.md#-architecture)
5. Set up Grafana dashboards
6. Run load tests and record benchmarks

## 💡 Tips

- Watch the logs while testing - they're very informative
- The EMAIL job handler has a 5% failure rate to demo retries
- IMAGE_PROCESSING jobs take 2-3 seconds - good for testing concurrency
- Use priority 8-10 for jobs you want processed immediately
- Dead letter queue fills up only after max retry attempts

## 🎓 Learning Exercises

1. **Modify retry logic**: Change base delay in `application.yml`
2. **Add a new job type**: Create a new handler implementing `JobHandler`
3. **Increase workers**: Add `worker-3` in `docker-compose.yml`
4. **Test at scale**: Submit 1000 jobs and measure throughput
5. **Break things**: Kill workers, stop DB, see how system recovers

Happy job queueing! 🚀
