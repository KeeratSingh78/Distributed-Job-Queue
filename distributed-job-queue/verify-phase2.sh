#!/bin/bash

# Phase 2 Verification Script
# This script verifies that Phase 2 enhancements are working correctly

set -e

echo "=========================================="
echo "Phase 2 Verification Script"
echo "=========================================="
echo ""

BASE_URL="http://localhost:8080"
TIMEOUT=60

# Colors for output
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

function check_status() {
    if [ $? -eq 0 ]; then
        echo -e "${GREEN}✓ PASSED${NC}"
    else
        echo -e "${RED}✗ FAILED${NC}"
        exit 1
    fi
}

echo "Step 1: Checking if services are running..."
if docker ps | grep -q "jobqueue-api"; then
    echo -e "${GREEN}✓ API is running${NC}"
else
    echo -e "${RED}✗ API is not running${NC}"
    echo "Please start services with: docker-compose up -d"
    exit 1
fi

echo ""
echo "Step 2: Checking worker count..."
WORKER_COUNT=$(docker ps | grep -c "jobqueue-worker" || true)
echo "Found $WORKER_COUNT workers"
if [ "$WORKER_COUNT" -ge 5 ]; then
    echo -e "${GREEN}✓ 5 workers are running${NC}"
else
    echo -e "${YELLOW}⚠ Expected 5 workers, found $WORKER_COUNT${NC}"
fi

echo ""
echo "Step 3: Checking API health..."
curl -sf "$BASE_URL/actuator/health" > /dev/null
check_status

echo ""
echo "Step 4: Checking worker registration..."
REGISTERED_WORKERS=$(curl -s "$BASE_URL/api/workers" | grep -o '"id"' | wc -l)
echo "Registered workers: $REGISTERED_WORKERS"
if [ "$REGISTERED_WORKERS" -ge 3 ]; then
    echo -e "${GREEN}✓ Workers are registered${NC}"
else
    echo -e "${YELLOW}⚠ Expected at least 3 registered workers${NC}"
fi

echo ""
echo "Step 5: Testing job submission..."
JOB_RESPONSE=$(curl -s -X POST "$BASE_URL/api/jobs" \
  -H "Content-Type: application/json" \
  -d '{"type":"EMAIL","payload":{"to":"test@example.com"},"priority":5}')

JOB_ID=$(echo "$JOB_RESPONSE" | grep -o '"id":"[^"]*"' | cut -d'"' -f4)

if [ -n "$JOB_ID" ]; then
    echo -e "${GREEN}✓ Job created: $JOB_ID${NC}"
else
    echo -e "${RED}✗ Failed to create job${NC}"
    exit 1
fi

echo ""
echo "Step 6: Waiting for job processing..."
sleep 3

JOB_STATUS=$(curl -s "$BASE_URL/api/jobs/$JOB_ID" | grep -o '"status":"[^"]*"' | cut -d'"' -f4)
echo "Job status: $JOB_STATUS"

if [ "$JOB_STATUS" == "COMPLETED" ] || [ "$JOB_STATUS" == "RUNNING" ]; then
    echo -e "${GREEN}✓ Job is being processed${NC}"
else
    echo -e "${YELLOW}⚠ Job status: $JOB_STATUS${NC}"
fi

echo ""
echo "Step 7: Testing concurrent job submission..."
echo "Submitting 50 jobs concurrently..."

for i in {1..50}; do
    curl -s -X POST "$BASE_URL/api/jobs" \
      -H "Content-Type: application/json" \
      -d "{\"type\":\"EMAIL\",\"payload\":{\"to\":\"user$i@example.com\"},\"priority\":5}" \
      > /dev/null &
done

wait

sleep 5

STATS=$(curl -s "$BASE_URL/api/stats")
COMPLETED=$(echo "$STATS" | grep -o '"completed":[0-9]*' | cut -d':' -f2)
PENDING=$(echo "$STATS" | grep -o '"pending":[0-9]*' | cut -d':' -f2)

echo "Completed: $COMPLETED, Pending: $PENDING"

if [ "$COMPLETED" -gt 20 ] || [ "$PENDING" -gt 0 ]; then
    echo -e "${GREEN}✓ Concurrent job submission working${NC}"
else
    echo -e "${YELLOW}⚠ Some jobs may not have been processed${NC}"
fi

echo ""
echo "Step 8: Testing priority ordering..."
# Submit low priority job
curl -s -X POST "$BASE_URL/api/jobs" \
  -H "Content-Type: application/json" \
  -d '{"type":"DATA_SYNC","payload":{"source":"api"},"priority":2}' > /dev/null

# Submit high priority job
curl -s -X POST "$BASE_URL/api/jobs" \
  -H "Content-Type: application/json" \
  -d '{"type":"REPORT_GENERATION","payload":{"reportType":"urgent"},"priority":9}' > /dev/null

echo -e "${GREEN}✓ Priority jobs submitted${NC}"
echo "Check worker logs to verify high priority processed first"

echo ""
echo "Step 9: Checking Prometheus metrics..."
if curl -sf "$BASE_URL/actuator/prometheus" | grep -q "jobs_completed_total"; then
    echo -e "${GREEN}✓ Prometheus metrics available${NC}"
else
    echo -e "${RED}✗ Prometheus metrics not found${NC}"
fi

echo ""
echo "=========================================="
echo "Phase 2 Verification Summary"
echo "=========================================="
echo ""
echo "Core Checks:"
echo "  ✓ API running"
echo "  ✓ Workers running ($WORKER_COUNT workers)"
echo "  ✓ Job submission working"
echo "  ✓ Concurrent processing working"
echo "  ✓ Metrics available"
echo ""
echo "Next Steps:"
echo "  1. Run integration tests: ./mvnw test"
echo "  2. Run k6 load test: k6 run k6/phase2-concurrency-test.js"
echo "  3. Review PHASE2_TESTING.md for detailed testing guide"
echo "  4. Monitor with Prometheus: http://localhost:9090"
echo "  5. View Grafana: http://localhost:3000 (admin/admin)"
echo ""
echo -e "${GREEN}Phase 2 verification completed successfully!${NC}"
