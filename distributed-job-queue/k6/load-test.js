import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';

const errorRate = new Rate('errors');

export let options = {
  stages: [
    { duration: '30s', target: 10 },  // Ramp up to 10 users
    { duration: '1m', target: 50 },   // Ramp up to 50 users
    { duration: '2m', target: 50 },   // Stay at 50 users
    { duration: '30s', target: 0 },   // Ramp down to 0 users
  ],
  thresholds: {
    http_req_duration: ['p(95)<500'], // 95% of requests should be below 500ms
    errors: ['rate<0.1'],             // Error rate should be below 10%
  },
};

const BASE_URL = 'http://localhost:8080';

const jobTypes = ['EMAIL', 'IMAGE_PROCESSING', 'REPORT_GENERATION', 'DATA_SYNC'];

function getRandomJobType() {
  return jobTypes[Math.floor(Math.random() * jobTypes.length)];
}

function getPayloadForType(type) {
  switch (type) {
    case 'EMAIL':
      return {
        to: `user${Math.floor(Math.random() * 1000)}@example.com`,
        subject: 'Test Email',
        body: 'This is a test email from load testing.'
      };
    case 'IMAGE_PROCESSING':
      return {
        imageId: `img-${Math.floor(Math.random() * 10000)}`,
        width: 800,
        height: 600,
        format: 'jpeg'
      };
    case 'REPORT_GENERATION':
      return {
        reportType: 'monthly',
        userId: `user-${Math.floor(Math.random() * 100)}`,
        dateRange: '2024-01-01 to 2024-01-31'
      };
    case 'DATA_SYNC':
      return {
        source: 'external-api',
        destination: 'internal-db',
        batchSize: 100
      };
    default:
      return {};
  }
}

export default function () {
  const jobType = getRandomJobType();
  const payload = {
    type: jobType,
    payload: getPayloadForType(jobType),
    priority: Math.floor(Math.random() * 10) + 1,
    maxAttempts: 3
  };

  // Create job
  let createRes = http.post(
    `${BASE_URL}/api/jobs`,
    JSON.stringify(payload),
    {
      headers: { 'Content-Type': 'application/json' },
    }
  );

  let success = check(createRes, {
    'job created successfully': (r) => r.status === 201,
  });

  errorRate.add(!success);

  if (success && Math.random() < 0.3) {
    // 30% of the time, check the job status
    let jobId = JSON.parse(createRes.body).id;
    
    sleep(1); // Wait a bit
    
    let getRes = http.get(`${BASE_URL}/api/jobs/${jobId}`);
    check(getRes, {
      'job retrieved successfully': (r) => r.status === 200,
    });
  }

  if (Math.random() < 0.1) {
    // 10% of the time, check stats
    let statsRes = http.get(`${BASE_URL}/api/stats`);
    check(statsRes, {
      'stats retrieved successfully': (r) => r.status === 200,
    });
  }

  sleep(Math.random() * 2); // Random sleep between 0-2 seconds
}

export function handleSummary(data) {
  return {
    'stdout': textSummary(data, { indent: ' ', enableColors: true }),
    'load-test-results.json': JSON.stringify(data),
  };
}

function textSummary(data, options) {
  const indent = options.indent || '';
  const enableColors = options.enableColors || false;
  
  let summary = '\n';
  summary += indent + '=== Load Test Summary ===\n\n';
  
  const metrics = data.metrics;
  
  if (metrics.http_reqs) {
    summary += indent + `Total Requests: ${metrics.http_reqs.values.count}\n`;
  }
  
  if (metrics.http_req_duration) {
    summary += indent + `Request Duration:\n`;
    summary += indent + `  avg: ${metrics.http_req_duration.values.avg.toFixed(2)}ms\n`;
    summary += indent + `  p95: ${metrics.http_req_duration.values['p(95)'].toFixed(2)}ms\n`;
    summary += indent + `  p99: ${metrics.http_req_duration.values['p(99)'].toFixed(2)}ms\n`;
  }
  
  if (metrics.errors) {
    summary += indent + `Error Rate: ${(metrics.errors.values.rate * 100).toFixed(2)}%\n`;
  }
  
  return summary;
}
