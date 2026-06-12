import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate, Counter, Trend } from 'k6/metrics';

const errorRate = new Rate('errors');
const jobsCreated = new Counter('jobs_created');
const jobsCompleted = new Counter('jobs_completed');
const jobLatency = new Trend('job_end_to_end_latency');

export let options = {
  scenarios: {
    // Scenario 1: Heavy burst load - test worker saturation
    burst_load: {
      executor: 'constant-arrival-rate',
      rate: 100, // 100 jobs per second
      timeUnit: '1s',
      duration: '30s',
      preAllocatedVUs: 50,
      maxVUs: 100,
      exec: 'submitJobs',
      startTime: '0s',
    },
    // Scenario 2: Sustained high load
    sustained_load: {
      executor: 'constant-vus',
      vus: 50,
      duration: '2m',
      exec: 'submitAndVerify',
      startTime: '30s',
    },
    // Scenario 3: Mixed priority jobs
    priority_test: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '30s', target: 20 },
        { duration: '1m', target: 20 },
      ],
      exec: 'priorityJobs',
      startTime: '2m30s',
    },
    // Scenario 4: Stats monitoring
    monitor: {
      executor: 'constant-vus',
      vus: 1,
      duration: '5m',
      exec: 'monitorStats',
      startTime: '0s',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<1000', 'p(99)<2000'],
    errors: ['rate<0.05'], // Less than 5% error rate
    'jobs_completed': ['count>500'], // At least 500 jobs completed
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

const jobTypes = ['EMAIL', 'IMAGE_PROCESSING', 'REPORT_GENERATION', 'DATA_SYNC'];

function getRandomJobType() {
  return jobTypes[Math.floor(Math.random() * jobTypes.length)];
}

function getPayloadForType(type) {
  switch (type) {
    case 'EMAIL':
      return {
        to: `user${__VU}-${__ITER}@example.com`,
        subject: 'Load Test Email',
        body: 'Testing concurrency'
      };
    case 'IMAGE_PROCESSING':
      return {
        imageId: `img-${__VU}-${__ITER}`,
        width: 1920,
        height: 1080,
        format: 'png'
      };
    case 'REPORT_GENERATION':
      return {
        reportType: 'quarterly',
        userId: `user-${__VU}`,
        dateRange: '2024-Q1'
      };
    case 'DATA_SYNC':
      return {
        source: 'api',
        destination: 'db',
        batchSize: 500
      };
    default:
      return {};
  }
}

// Scenario 1: Just submit jobs as fast as possible
export function submitJobs() {
  const jobType = getRandomJobType();
  const payload = {
    type: jobType,
    payload: getPayloadForType(jobType),
    priority: Math.floor(Math.random() * 10) + 1,
    maxAttempts: 3
  };

  let res = http.post(
    `${BASE_URL}/api/jobs`,
    JSON.stringify(payload),
    { headers: { 'Content-Type': 'application/json' } }
  );

  let success = check(res, {
    'job created': (r) => r.status === 201,
  });

  errorRate.add(!success);
  if (success) {
    jobsCreated.add(1);
  }
}

// Scenario 2: Submit and verify completion
export function submitAndVerify() {
  const jobType = 'EMAIL'; // Fast job type
  const payload = {
    type: jobType,
    payload: getPayloadForType(jobType),
    priority: 5,
    maxAttempts: 3
  };

  const startTime = Date.now();

  let createRes = http.post(
    `${BASE_URL}/api/jobs`,
    JSON.stringify(payload),
    { headers: { 'Content-Type': 'application/json' } }
  );

  let success = check(createRes, {
    'job created': (r) => r.status === 201,
  });

  errorRate.add(!success);

  if (success) {
    jobsCreated.add(1);
    let jobId = JSON.parse(createRes.body).id;

    // Poll for completion (max 10 seconds)
    let maxAttempts = 20;
    let completed = false;

    for (let i = 0; i < maxAttempts; i++) {
      sleep(0.5);
      
      let statusRes = http.get(`${BASE_URL}/api/jobs/${jobId}`);
      if (statusRes.status === 200) {
        let job = JSON.parse(statusRes.body);
        if (job.status === 'COMPLETED') {
          completed = true;
          jobsCompleted.add(1);
          const latency = Date.now() - startTime;
          jobLatency.add(latency);
          break;
        } else if (job.status === 'FAILED' || job.status === 'DEAD_LETTER') {
          break;
        }
      }
    }

    check(null, {
      'job completed in time': () => completed,
    });
  }
}

// Scenario 3: Test priority handling
export function priorityJobs() {
  // Submit mix of low, medium, high priority
  const priorities = [1, 5, 10];
  const priority = priorities[Math.floor(Math.random() * priorities.length)];
  
  const payload = {
    type: 'EMAIL',
    payload: getPayloadForType('EMAIL'),
    priority: priority,
    maxAttempts: 3
  };

  let res = http.post(
    `${BASE_URL}/api/jobs`,
    JSON.stringify(payload),
    { headers: { 'Content-Type': 'application/json' } }
  );

  let success = check(res, {
    'priority job created': (r) => r.status === 201,
  });

  errorRate.add(!success);
  sleep(0.5);
}

// Scenario 4: Monitor system stats
export function monitorStats() {
  let statsRes = http.get(`${BASE_URL}/api/stats`);
  
  if (statsRes.status === 200) {
    let stats = JSON.parse(statsRes.body);
    console.log(`[STATS] Pending: ${stats.pending}, Running: ${stats.running}, ` +
                `Completed: ${stats.completed}, Failed: ${stats.failed}, ` +
                `Workers: ${stats.activeWorkers}`);
  }

  // Check workers
  let workersRes = http.get(`${BASE_URL}/api/workers`);
  if (workersRes.status === 200) {
    let workers = JSON.parse(workersRes.body);
    console.log(`[WORKERS] Active workers: ${workers.length}`);
  }

  sleep(5); // Check every 5 seconds
}

export function handleSummary(data) {
  console.log('\n========================================');
  console.log('Phase 2 Concurrency Test Results');
  console.log('========================================\n');

  const metrics = data.metrics;

  if (metrics.http_reqs) {
    console.log(`Total HTTP Requests: ${metrics.http_reqs.values.count}`);
  }

  if (metrics.jobs_created) {
    console.log(`Jobs Created: ${metrics.jobs_created.values.count}`);
  }

  if (metrics.jobs_completed) {
    console.log(`Jobs Completed: ${metrics.jobs_completed.values.count}`);
  }

  if (metrics.job_end_to_end_latency) {
    console.log('\nEnd-to-End Job Latency:');
    console.log(`  avg: ${metrics.job_end_to_end_latency.values.avg.toFixed(2)}ms`);
    console.log(`  p50: ${metrics.job_end_to_end_latency.values.med.toFixed(2)}ms`);
    console.log(`  p95: ${metrics.job_end_to_end_latency.values['p(95)'].toFixed(2)}ms`);
    console.log(`  p99: ${metrics.job_end_to_end_latency.values['p(99)'].toFixed(2)}ms`);
    console.log(`  max: ${metrics.job_end_to_end_latency.values.max.toFixed(2)}ms`);
  }

  if (metrics.http_req_duration) {
    console.log('\nAPI Response Time:');
    console.log(`  avg: ${metrics.http_req_duration.values.avg.toFixed(2)}ms`);
    console.log(`  p95: ${metrics.http_req_duration.values['p(95)'].toFixed(2)}ms`);
    console.log(`  p99: ${metrics.http_req_duration.values['p(99)'].toFixed(2)}ms`);
  }

  if (metrics.errors) {
    console.log(`\nError Rate: ${(metrics.errors.values.rate * 100).toFixed(2)}%`);
  }

  console.log('\n========================================\n');

  return {
    'stdout': '',
    'phase2-results.json': JSON.stringify(data, null, 2),
  };
}
