const {
  Document, Packer, Paragraph, TextRun, Table, TableRow, TableCell,
  HeadingLevel, AlignmentType, BorderStyle, WidthType, ShadingType,
  PageNumber, LevelFormat, PageBreak, Header, Footer, Tab,
  TabStopType, TabStopPosition
} = require('docx');
const fs = require('fs');

const CONTENT_WIDTH = 9360;
const COL_HALF = 4680;
const COL_THIRD = 3120;
const COL_LABEL = 2000;
const COL_VALUE = 7360;

const border = { style: BorderStyle.SINGLE, size: 1, color: "CCCCCC" };
const borders = { top: border, bottom: border, left: border, right: border };
const noBorders = {
  top: { style: BorderStyle.NONE, size: 0, color: "FFFFFF" },
  bottom: { style: BorderStyle.NONE, size: 0, color: "FFFFFF" },
  left: { style: BorderStyle.NONE, size: 0, color: "FFFFFF" },
  right: { style: BorderStyle.NONE, size: 0, color: "FFFFFF" },
};

function h1(text) {
  return new Paragraph({
    heading: HeadingLevel.HEADING_1,
    spacing: { before: 360, after: 120 },
    children: [new TextRun({ text, font: "Arial", size: 32, bold: true, color: "1F4E79" })]
  });
}

function h2(text) {
  return new Paragraph({
    heading: HeadingLevel.HEADING_2,
    spacing: { before: 280, after: 80 },
    children: [new TextRun({ text, font: "Arial", size: 26, bold: true, color: "2E75B6" })]
  });
}

function h3(text) {
  return new Paragraph({
    spacing: { before: 200, after: 60 },
    children: [new TextRun({ text, font: "Arial", size: 22, bold: true, color: "333333" })]
  });
}

function p(text, opts = {}) {
  return new Paragraph({
    spacing: { before: 60, after: 80 },
    children: [new TextRun({ text, font: "Arial", size: 22, color: "333333", ...opts })]
  });
}

function bullet(text, bold = false) {
  return new Paragraph({
    numbering: { reference: "bullets", level: 0 },
    spacing: { before: 40, after: 40 },
    children: [new TextRun({ text, font: "Arial", size: 22, bold, color: "333333" })]
  });
}

function subbullet(text) {
  return new Paragraph({
    numbering: { reference: "subbullets", level: 1 },
    spacing: { before: 30, after: 30 },
    children: [new TextRun({ text, font: "Arial", size: 20, color: "555555" })]
  });
}

function codeBlock(lines) {
  return new Paragraph({
    spacing: { before: 80, after: 80 },
    shading: { fill: "F2F2F2", type: ShadingType.CLEAR },
    border: {
      top: border,
      left: { style: BorderStyle.SINGLE, size: 8, color: "2E75B6" },
      bottom: border,
      right: border
    },
    children: lines.map((line, i) => new TextRun({
      text: line,
      font: "Courier New",
      size: 18,
      color: "1A1A2E",
      break: i > 0 ? 1 : 0
    }))
  });
}

function divider() {
  return new Paragraph({
    spacing: { before: 160, after: 160 },
    border: { bottom: { style: BorderStyle.SINGLE, size: 4, color: "CCCCCC" } },
    children: [new TextRun("")]
  });
}

function badge(label, fill, textColor) {
  return new TableCell({
    borders: noBorders,
    shading: { fill, type: ShadingType.CLEAR },
    margins: { top: 60, bottom: 60, left: 100, right: 100 },
    children: [new Paragraph({
      alignment: AlignmentType.CENTER,
      children: [new TextRun({ text: label, font: "Arial", size: 18, bold: true, color: textColor })]
    })]
  });
}

function infoTable(rows) {
  return new Table({
    width: { size: CONTENT_WIDTH, type: WidthType.DXA },
    columnWidths: [COL_LABEL, COL_VALUE],
    rows: rows.map(([label, value]) => new TableRow({
      children: [
        new TableCell({
          borders,
          width: { size: COL_LABEL, type: WidthType.DXA },
          shading: { fill: "EBF3FB", type: ShadingType.CLEAR },
          margins: { top: 80, bottom: 80, left: 120, right: 120 },
          children: [new Paragraph({ children: [new TextRun({ text: label, font: "Arial", size: 20, bold: true, color: "1F4E79" })] })]
        }),
        new TableCell({
          borders,
          width: { size: COL_VALUE, type: WidthType.DXA },
          margins: { top: 80, bottom: 80, left: 120, right: 120 },
          children: [new Paragraph({ children: [new TextRun({ text: value, font: "Arial", size: 20, color: "333333" })] })]
        })
      ]
    }))
  });
}

function threeColTable(headers, rows, fills = ["1F4E79", "2E75B6", "185F8A"]) {
  const headerRow = new TableRow({
    children: headers.map((h, i) => new TableCell({
      borders,
      width: { size: COL_THIRD, type: WidthType.DXA },
      shading: { fill: fills[i] || "1F4E79", type: ShadingType.CLEAR },
      margins: { top: 80, bottom: 80, left: 120, right: 120 },
      children: [new Paragraph({ alignment: AlignmentType.CENTER, children: [new TextRun({ text: h, font: "Arial", size: 20, bold: true, color: "FFFFFF" })] })]
    }))
  });
  const dataRows = rows.map((row, ri) => new TableRow({
    children: row.map(cell => new TableCell({
      borders,
      width: { size: COL_THIRD, type: WidthType.DXA },
      shading: { fill: ri % 2 === 0 ? "F7FBFF" : "FFFFFF", type: ShadingType.CLEAR },
      margins: { top: 80, bottom: 80, left: 120, right: 120 },
      children: [new Paragraph({ children: [new TextRun({ text: cell, font: "Arial", size: 20, color: "333333" })] })]
    }))
  }));
  return new Table({
    width: { size: CONTENT_WIDTH, type: WidthType.DXA },
    columnWidths: [COL_THIRD, COL_THIRD, COL_THIRD],
    rows: [headerRow, ...dataRows]
  });
}

function twoColTable(headers, rows) {
  const headerRow = new TableRow({
    children: headers.map(h => new TableCell({
      borders,
      width: { size: COL_HALF, type: WidthType.DXA },
      shading: { fill: "1F4E79", type: ShadingType.CLEAR },
      margins: { top: 80, bottom: 80, left: 120, right: 120 },
      children: [new Paragraph({ alignment: AlignmentType.CENTER, children: [new TextRun({ text: h, font: "Arial", size: 20, bold: true, color: "FFFFFF" })] })]
    }))
  });
  const dataRows = rows.map((row, ri) => new TableRow({
    children: row.map(cell => new TableCell({
      borders,
      width: { size: COL_HALF, type: WidthType.DXA },
      shading: { fill: ri % 2 === 0 ? "F7FBFF" : "FFFFFF", type: ShadingType.CLEAR },
      margins: { top: 80, bottom: 80, left: 120, right: 120 },
      children: [new Paragraph({ children: [new TextRun({ text: cell, font: "Arial", size: 20, color: "333333" })] })]
    }))
  }));
  return new Table({
    width: { size: CONTENT_WIDTH, type: WidthType.DXA },
    columnWidths: [COL_HALF, COL_HALF],
    rows: [headerRow, ...dataRows]
  });
}

function sectionNote(text, fill = "FFF9E6", borderColor = "F0C040") {
  return new Paragraph({
    spacing: { before: 100, after: 100 },
    border: { left: { style: BorderStyle.SINGLE, size: 12, color: borderColor } },
    shading: { fill, type: ShadingType.CLEAR },
    children: [new TextRun({ text, font: "Arial", size: 20, color: "5C4A00", italics: true })]
  });
}

const doc = new Document({
  numbering: {
    config: [
      {
        reference: "bullets",
        levels: [{
          level: 0, format: LevelFormat.BULLET, text: "\u2022",
          alignment: AlignmentType.LEFT,
          style: { paragraph: { indent: { left: 540, hanging: 360 } } }
        }]
      },
      {
        reference: "subbullets",
        levels: [
          { level: 0, format: LevelFormat.BULLET, text: "\u2022", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 540, hanging: 360 } } } },
          { level: 1, format: LevelFormat.BULLET, text: "\u25E6", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 900, hanging: 360 } } } }
        ]
      },
      {
        reference: "numbered",
        levels: [{
          level: 0, format: LevelFormat.DECIMAL, text: "%1.",
          alignment: AlignmentType.LEFT,
          style: { paragraph: { indent: { left: 540, hanging: 360 } } }
        }]
      }
    ]
  },
  styles: {
    default: { document: { run: { font: "Arial", size: 22 } } },
    paragraphStyles: [
      { id: "Heading1", name: "Heading 1", basedOn: "Normal", next: "Normal", quickFormat: true, run: { size: 32, bold: true, font: "Arial" }, paragraph: { spacing: { before: 360, after: 120 }, outlineLevel: 0 } },
      { id: "Heading2", name: "Heading 2", basedOn: "Normal", next: "Normal", quickFormat: true, run: { size: 26, bold: true, font: "Arial" }, paragraph: { spacing: { before: 280, after: 80 }, outlineLevel: 1 } },
    ]
  },
  sections: [{
    properties: {
      page: {
        size: { width: 12240, height: 15840 },
        margin: { top: 1440, right: 1260, bottom: 1440, left: 1260 }
      }
    },
    headers: {
      default: new Header({
        children: [new Paragraph({
          border: { bottom: { style: BorderStyle.SINGLE, size: 4, color: "2E75B6" } },
          children: [
            new TextRun({ text: "Distributed Job Queue System  |  PRD & Project Specification", font: "Arial", size: 18, color: "555555" }),
            new TextRun({ text: "\t", font: "Arial", size: 18 }),
            new TextRun({ text: "Confidential", font: "Arial", size: 18, color: "999999", italics: true })
          ],
          tabStops: [{ type: TabStopType.RIGHT, position: TabStopPosition.MAX }]
        })]
      })
    },
    footers: {
      default: new Footer({
        children: [new Paragraph({
          border: { top: { style: BorderStyle.SINGLE, size: 4, color: "2E75B6" } },
          children: [
            new TextRun({ text: "Page ", font: "Arial", size: 18, color: "888888" }),
            new TextRun({ children: [PageNumber.CURRENT], font: "Arial", size: 18, color: "888888" }),
            new TextRun({ text: " of ", font: "Arial", size: 18, color: "888888" }),
            new TextRun({ children: [PageNumber.TOTAL_PAGES], font: "Arial", size: 18, color: "888888" }),
          ]
        })]
      })
    },
    children: [

      // ─── COVER ───────────────────────────────────────────────
      new Paragraph({ spacing: { before: 1200, after: 0 }, children: [new TextRun("")] }),
      new Paragraph({
        alignment: AlignmentType.CENTER,
        spacing: { before: 0, after: 160 },
        children: [new TextRun({ text: "PRODUCT REQUIREMENTS DOCUMENT", font: "Arial", size: 22, color: "888888", bold: true })]
      }),
      new Paragraph({
        alignment: AlignmentType.CENTER,
        spacing: { before: 0, after: 80 },
        children: [new TextRun({ text: "Distributed Job Queue System", font: "Arial", size: 52, bold: true, color: "1F4E79" })]
      }),
      new Paragraph({
        alignment: AlignmentType.CENTER,
        spacing: { before: 0, after: 400 },
        children: [new TextRun({ text: "Backend Engineering Portfolio Project", font: "Arial", size: 26, color: "2E75B6", italics: true })]
      }),
      new Paragraph({
        alignment: AlignmentType.CENTER,
        spacing: { before: 0, after: 80 },
        children: [new TextRun({ text: "Java 21  \u2022  Spring Boot 3.2  \u2022  PostgreSQL 15  \u2022  Docker  \u2022  AWS ECS Fargate", font: "Arial", size: 22, color: "555555" })]
      }),
      new Paragraph({ spacing: { before: 600, after: 0 }, children: [new TextRun("")] }),
      infoTable([
        ["Author", "BCA Student — Christ University"],
        ["Version", "1.0"],
        ["Status", "Ready to Build"],
        ["Target", "20+ LPA Backend / SDE Roles"],
        ["Timeline", "12 Weeks (3 Months)"],
        ["Stack", "Java 21, Spring Boot 3.2, PostgreSQL 15, Docker, AWS"]
      ]),
      new Paragraph({ children: [new PageBreak()] }),

      // ─── 1. OVERVIEW ─────────────────────────────────────────
      h1("1. Project Overview"),
      p("A distributed background job processing system built from scratch in Java and Spring Boot, backed by PostgreSQL. Inspired by how Celery, BullMQ, Sidekiq, and AWS SQS work internally — but built without using any of them as a dependency."),
      p("The system allows clients to submit jobs via a REST API. Multiple worker nodes pick up jobs concurrently without conflicts, execute job handlers, retry on failure with exponential backoff, and move unrecoverable jobs to a Dead Letter Queue. Everything is observable via Prometheus metrics and a Grafana dashboard."),

      h2("1.1 Problem Statement"),
      p("In production backend systems, long-running tasks — sending emails, processing images, generating reports, syncing data — cannot run inside the HTTP request cycle. They need to run asynchronously in the background. This project solves that problem by building the infrastructure that makes asynchronous processing reliable, observable, and fault-tolerant."),

      h2("1.2 Goals"),
      bullet("Process background jobs reliably across multiple concurrent worker nodes"),
      bullet("Guarantee no job is lost even if a worker crashes mid-execution"),
      bullet("Retry failed jobs with exponential backoff and route unrecoverable jobs to DLQ"),
      bullet("Provide full observability — metrics, logs, dashboard"),
      bullet("Deploy on AWS with auto-scaling workers based on queue depth"),
      bullet("Demonstrate distributed systems, concurrency, fault tolerance in one project"),

      h2("1.3 Non-Goals"),
      bullet("Not a message broker replacement — no pub/sub fan-out"),
      bullet("No frontend application — REST API and minimal stats dashboard only"),
      bullet("No multi-tenancy — single system, single database"),
      bullet("Not a Kafka replacement — optimised for job processing, not event streaming"),

      divider(),

      // ─── 2. ARCHITECTURE ──────────────────────────────────────
      h1("2. System Architecture"),

      h2("2.1 High-Level Design"),
      codeBlock([
        "  Client (REST API call)",
        "       |",
        "       v",
        "  API Layer (Spring Boot) ──── POST /api/jobs ──── jobs table (PostgreSQL)",
        "                                                         |",
        "                                    ┌────────────────────┴────────────────────┐",
        "                               Worker 1                                  Worker 2",
        "                          (ThreadPool x5)                           (ThreadPool x5)",
        "                               |                                         |",
        "                        SELECT FOR UPDATE                        SELECT FOR UPDATE",
        "                          SKIP LOCKED                              SKIP LOCKED",
        "                               |                                         |",
        "                    Execute Job Handler                       Execute Job Handler",
        "                      |            |                            |            |",
        "                 COMPLETED       FAILED                   COMPLETED       FAILED",
        "                                   |                                       |",
        "                              Retry Logic ──── max exceeded ──── Dead Letter Queue",
        "                                   |",
        "                          Metrics (Micrometer)",
        "                                   |",
        "                          Prometheus  ──── Grafana Dashboard"
      ]),

      h2("2.2 Component Breakdown"),
      twoColTable(
        ["Component", "Responsibility"],
        [
          ["REST API", "Accept job submissions, return status, expose DLQ and analytics endpoints"],
          ["Job Store (PostgreSQL)", "Single source of truth for all jobs, state, retry info, worker assignments"],
          ["Worker Node", "Polls DB, locks jobs atomically, executes handlers in thread pool"],
          ["Retry Engine", "Calculates next_retry_at, promotes to DLQ after max attempts"],
          ["Heartbeat System", "Workers ping DB every 10s, sweeper reclaims jobs from dead workers"],
          ["Scheduler", "Handles delayed jobs (run_at), recurring cron jobs"],
          ["Metrics Exporter", "Micrometer counters and timers exposed to Prometheus endpoint"],
          ["Grafana Dashboard", "Visualises queue depth, throughput, failure rate, worker health"]
        ]
      ),

      new Paragraph({ spacing: { before: 160 }, children: [new TextRun("")] }),
      h2("2.3 Job Status Lifecycle"),
      codeBlock([
        "  PENDING",
        "     |",
        "     v  (worker picks up)",
        "  RUNNING",
        "     |",
        "     |── success ──> COMPLETED",
        "     |",
        "     └── failure ──> attempt_count < max_attempts ──> PENDING (with next_retry_at)",
        "                          |",
        "                     attempt_count >= max_attempts",
        "                          |",
        "                          v",
        "                     DEAD_LETTER ──> dead_letter_jobs table"
      ]),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 3. DATABASE ──────────────────────────────────────────
      h1("3. Database Schema"),
      sectionNote("Use Flyway for all migrations. Never use spring.jpa.hibernate.ddl-auto=update in production. Every schema change is a versioned SQL file in db/migration/."),

      h2("3.1 jobs table (core)"),
      codeBlock([
        "CREATE TABLE jobs (",
        "  id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),",
        "  type            VARCHAR(100) NOT NULL,",
        "  payload         JSONB,",
        "  status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',",
        "  priority        INT DEFAULT 5,",
        "  attempt_count   INT DEFAULT 0,",
        "  max_attempts    INT DEFAULT 3,",
        "  next_retry_at   TIMESTAMP,",
        "  run_at          TIMESTAMP DEFAULT NOW(),",
        "  worker_id       VARCHAR(100),",
        "  failure_reason  TEXT,",
        "  created_at      TIMESTAMP DEFAULT NOW(),",
        "  updated_at      TIMESTAMP DEFAULT NOW()",
        ");",
        "",
        "-- Critical: partial index on PENDING jobs only for fast pickup query",
        "CREATE INDEX idx_jobs_pending",
        "  ON jobs(priority DESC, created_at ASC)",
        "  WHERE status = 'PENDING';",
        "",
        "-- For retry sweeper",
        "CREATE INDEX idx_jobs_retry",
        "  ON jobs(next_retry_at)",
        "  WHERE status = 'FAILED';"
      ]),

      h2("3.2 dead_letter_jobs table"),
      codeBlock([
        "CREATE TABLE dead_letter_jobs (",
        "  id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),",
        "  original_job_id UUID NOT NULL,",
        "  type            VARCHAR(100),",
        "  payload         JSONB,",
        "  failure_reason  TEXT,",
        "  attempt_count   INT,",
        "  failed_at       TIMESTAMP DEFAULT NOW()",
        ");"
      ]),

      h2("3.3 workers table"),
      codeBlock([
        "CREATE TABLE workers (",
        "  id              VARCHAR(100) PRIMARY KEY,",
        "  last_heartbeat  TIMESTAMP DEFAULT NOW(),",
        "  status          VARCHAR(20) DEFAULT 'ACTIVE',",
        "  jobs_processed  INT DEFAULT 0,",
        "  started_at      TIMESTAMP DEFAULT NOW()",
        ");"
      ]),

      h2("3.4 The Most Important Query"),
      sectionNote("This single query is the foundation of the entire system. Understand it completely before writing any worker code."),
      codeBlock([
        "-- Atomically picks up exactly one PENDING job per worker",
        "-- SKIP LOCKED: if another worker already locked this row, skip it",
        "-- This prevents race conditions without any application-level coordination",
        "",
        "SELECT * FROM jobs",
        "WHERE status = 'PENDING'",
        "  AND run_at <= NOW()",
        "ORDER BY priority DESC, created_at ASC",
        "LIMIT 1",
        "FOR UPDATE SKIP LOCKED;"
      ]),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 4. API SPEC ──────────────────────────────────────────
      h1("4. REST API Specification"),

      h2("4.1 Jobs API"),
      threeColTable(
        ["Method + Path", "Description", "Response"],
        [
          ["POST /api/jobs", "Enqueue a new job", "201 + job object"],
          ["GET /api/jobs/:id", "Get job by ID", "200 + job object"],
          ["GET /api/jobs", "List jobs with filters", "200 + paginated list"],
          ["DELETE /api/jobs/:id", "Cancel a PENDING job", "204 No Content"],
          ["GET /api/jobs/:id/history", "Full status history", "200 + event list"]
        ]
      ),

      new Paragraph({ spacing: { before: 160 }, children: [new TextRun("")] }),
      h2("4.2 Dead Letter Queue API"),
      threeColTable(
        ["Method + Path", "Description", "Response"],
        [
          ["GET /api/dlq", "List all dead letter jobs", "200 + paginated list"],
          ["POST /api/dlq/:id/replay", "Move dead job back to PENDING", "200 + job object"],
          ["DELETE /api/dlq/:id", "Permanently discard dead job", "204 No Content"],
          ["GET /api/dlq/stats", "DLQ count by type", "200 + stats"]
        ]
      ),

      new Paragraph({ spacing: { before: 160 }, children: [new TextRun("")] }),
      h2("4.3 Workers + Stats API"),
      threeColTable(
        ["Method + Path", "Description", "Response"],
        [
          ["GET /api/workers", "List active workers + heartbeat", "200 + worker list"],
          ["GET /api/stats", "Queue depth by status", "200 + stats object"],
          ["GET /api/stats/throughput", "Jobs/min for last hour", "200 + time series"],
          ["GET /actuator/prometheus", "Prometheus metrics endpoint", "200 + metrics text"]
        ]
      ),

      new Paragraph({ spacing: { before: 160 }, children: [new TextRun("")] }),
      h2("4.4 Request / Response Shapes"),
      h3("POST /api/jobs — Request Body"),
      codeBlock([
        "{",
        "  \"type\": \"EMAIL\",",
        "  \"payload\": {",
        "    \"to\": \"user@example.com\",",
        "    \"subject\": \"Welcome!\",",
        "    \"body\": \"Thanks for signing up.\"",
        "  },",
        "  \"priority\": 7,",
        "  \"maxAttempts\": 3,",
        "  \"runAt\": \"2024-06-01T10:00:00Z\"",
        "}"
      ]),
      h3("Job Object — Response"),
      codeBlock([
        "{",
        "  \"id\": \"550e8400-e29b-41d4-a716-446655440000\",",
        "  \"type\": \"EMAIL\",",
        "  \"payload\": { \"to\": \"user@example.com\" },",
        "  \"status\": \"PENDING\",",
        "  \"priority\": 7,",
        "  \"attemptCount\": 0,",
        "  \"maxAttempts\": 3,",
        "  \"nextRetryAt\": null,",
        "  \"workerId\": null,",
        "  \"createdAt\": \"2024-06-01T09:00:00Z\",",
        "  \"updatedAt\": \"2024-06-01T09:00:00Z\"",
        "}"
      ]),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 5. FEATURES ──────────────────────────────────────────
      h1("5. Feature Specifications"),

      h2("5.1 Core Queue"),
      bullet("Jobs enqueued via POST /api/jobs, stored with status PENDING"),
      bullet("Workers poll database every 500ms using SELECT FOR UPDATE SKIP LOCKED"),
      bullet("Status transitions: PENDING → RUNNING → COMPLETED / FAILED"),
      bullet("JSONB payload — flexible, no schema changes needed for new job types"),
      bullet("Each job type maps to a registered JobHandler bean in Spring context"),

      h2("5.2 Concurrency"),
      bullet("Each worker instance runs a ThreadPoolExecutor — configurable thread count"),
      bullet("Multiple worker Docker containers run simultaneously"),
      bullet("SKIP LOCKED ensures zero double-pickup across all workers"),
      bullet("Configurable: MAX_WORKERS, THREAD_POOL_SIZE per worker via env vars"),
      bullet("Graceful shutdown — drain in-flight jobs before stopping, reject new pickups"),

      h2("5.3 Retry Mechanism"),
      bullet("On job failure: increment attempt_count, calculate next_retry_at"),
      bullet("Exponential backoff formula:", true),
      codeBlock([
        "delay = BASE_DELAY_MS * Math.pow(2, attemptCount)",
        "       + random(0, MAX_JITTER_MS)",
        "",
        "Example: base=5s, attempt 1=5s, attempt 2=10s, attempt 3=20s",
        "Jitter: +/- 1s random to prevent thundering herd"
      ]),
      bullet("When attempt_count >= max_attempts: copy to dead_letter_jobs, set status DEAD_LETTER"),
      bullet("Configurable per job type: max_attempts, base delay, max jitter"),

      h2("5.4 Dead Letter Queue"),
      bullet("DLQ stores original job ID, type, payload, failure reason, attempt count"),
      bullet("GET /api/dlq lists all dead jobs with pagination and filtering by type"),
      bullet("POST /api/dlq/:id/replay creates a new job from the dead job's payload"),
      bullet("Alert fires when DLQ size exceeds configurable threshold (default: 10)"),

      h2("5.5 Priority Scheduling"),
      bullet("Priority field: 1 (lowest) to 10 (highest), default 5"),
      bullet("Workers always process highest priority + oldest job first"),
      bullet("Priority aging: jobs waiting > 5 minutes get priority boosted by 1 to prevent starvation"),

      h2("5.6 Delayed and Scheduled Jobs"),
      bullet("Delayed jobs: set run_at to future timestamp, worker skips until time reached"),
      bullet("Recurring jobs: cron expression stored, scheduler re-enqueues on completion"),
      bullet("Built-in cron: DataSyncJob runs every 5 minutes via @Scheduled"),

      h2("5.7 Worker Heartbeat and Recovery"),
      bullet("Every worker updates last_heartbeat in workers table every 10 seconds"),
      bullet("Background sweeper runs every 30 seconds"),
      bullet("Sweeper logic:", true),
      codeBlock([
        "-- Find dead workers",
        "SELECT id FROM workers",
        "WHERE last_heartbeat < NOW() - INTERVAL '30 seconds';",
        "",
        "-- Reclaim their jobs",
        "UPDATE jobs SET status = 'PENDING', worker_id = NULL",
        "WHERE worker_id IN (dead_worker_ids)",
        "  AND status = 'RUNNING';"
      ]),
      bullet("Zero manual intervention needed when a worker crashes"),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 6. PROJECT STRUCTURE ──────────────────────────────────
      h1("6. Project Structure"),
      codeBlock([
        "distributed-job-queue/",
        "├── src/main/java/com/yourname/jobqueue/",
        "│   ├── api/",
        "│   │   ├── JobController.java",
        "│   │   ├── DlqController.java",
        "│   │   ├── StatsController.java",
        "│   │   └── dto/",
        "│   │       ├── CreateJobRequest.java",
        "│   │       └── JobResponse.java",
        "│   ├── domain/",
        "│   │   ├── Job.java",
        "│   │   ├── JobStatus.java",
        "│   │   ├── DeadLetterJob.java",
        "│   │   └── Worker.java",
        "│   ├── repository/",
        "│   │   ├── JobRepository.java",
        "│   │   ├── DeadLetterJobRepository.java",
        "│   │   └── WorkerRepository.java",
        "│   ├── service/",
        "│   │   ├── JobService.java",
        "│   │   ├── RetryService.java",
        "│   │   ├── DeadLetterService.java",
        "│   │   └── StatsService.java",
        "│   ├── worker/",
        "│   │   ├── JobWorker.java",
        "│   │   ├── WorkerHeartbeat.java",
        "│   │   ├── StaleJobSweeper.java",
        "│   │   └── handlers/",
        "│   │       ├── JobHandler.java       (interface)",
        "│   │       ├── EmailJobHandler.java",
        "│   │       ├── ImageProcessingJobHandler.java",
        "│   │       ├── ReportGenerationJobHandler.java",
        "│   │       └── DataSyncJobHandler.java",
        "│   └── config/",
        "│       ├── ThreadPoolConfig.java",
        "│       └── MetricsConfig.java",
        "├── src/main/resources/",
        "│   ├── application.yml",
        "│   ├── application-docker.yml",
        "│   └── db/migration/",
        "│       ├── V1__create_jobs_table.sql",
        "│       ├── V2__create_dead_letter_table.sql",
        "│       └── V3__create_workers_table.sql",
        "├── src/test/java/",
        "│   ├── JobWorkerIntegrationTest.java",
        "│   ├── RetryMechanismTest.java",
        "│   └── ConcurrencyTest.java",
        "├── docker/",
        "│   ├── Dockerfile",
        "│   └── docker-compose.yml",
        "├── k6/",
        "│   └── load-test.js",
        "├── grafana/",
        "│   └── dashboard.json",
        "└── README.md"
      ]),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 7. TECH STACK ────────────────────────────────────────
      h1("7. Technology Stack"),

      h2("7.1 Core Dependencies (pom.xml)"),
      twoColTable(
        ["Dependency", "Purpose"],
        [
          ["spring-boot-starter-web", "REST API layer"],
          ["spring-boot-starter-data-jpa", "Database access, entity management"],
          ["spring-boot-starter-actuator", "Health, metrics, Prometheus endpoint"],
          ["spring-boot-starter-validation", "Request body validation @Valid"],
          ["postgresql", "JDBC driver for PostgreSQL"],
          ["flyway-core", "Database migrations — versioned SQL files"],
          ["micrometer-registry-prometheus", "Export metrics to Prometheus format"],
          ["lombok", "Reduce boilerplate — @Data @Builder etc."],
          ["testcontainers-postgresql", "Spin up real PostgreSQL in integration tests"],
          ["spring-boot-starter-test", "JUnit 5, Mockito, Spring test support"]
        ]
      ),

      new Paragraph({ spacing: { before: 160 }, children: [new TextRun("")] }),
      h2("7.2 Infrastructure Stack"),
      twoColTable(
        ["Tool", "Role in Project"],
        [
          ["Docker + Docker Compose", "Local dev: run app + PostgreSQL + Prometheus + Grafana"],
          ["PostgreSQL 15", "Job store, DLQ, worker registry"],
          ["Prometheus", "Scrapes /actuator/prometheus every 15 seconds"],
          ["Grafana", "Dashboards on top of Prometheus data"],
          ["AWS ECR", "Container registry — push Docker images here"],
          ["AWS ECS Fargate", "Run API and worker containers serverlessly"],
          ["AWS RDS PostgreSQL", "Managed database in production"],
          ["AWS Secrets Manager", "DB credentials injected at runtime"],
          ["AWS CloudWatch", "Centralised log aggregation from ECS tasks"],
          ["k6", "Load testing — benchmark jobs/sec throughput"]
        ]
      ),

      new Paragraph({ spacing: { before: 160 }, children: [new TextRun("")] }),
      h2("7.3 application.yml"),
      codeBlock([
        "spring:",
        "  datasource:",
        "    url: jdbc:postgresql://localhost:5432/jobqueue",
        "    username: admin",
        "    password: password",
        "    hikari:",
        "      maximum-pool-size: 10",
        "      minimum-idle: 2",
        "      connection-timeout: 30000",
        "  jpa:",
        "    hibernate:",
        "      ddl-auto: validate",
        "    show-sql: false",
        "  flyway:",
        "    enabled: true",
        "    locations: classpath:db/migration",
        "",
        "worker:",
        "  thread-pool-size: 5",
        "  poll-interval-ms: 500",
        "  heartbeat-interval-ms: 10000",
        "  stale-threshold-seconds: 30",
        "",
        "retry:",
        "  base-delay-ms: 5000",
        "  max-jitter-ms: 1000",
        "",
        "management:",
        "  endpoints:",
        "    web:",
        "      exposure:",
        "        include: health,prometheus,info",
        "  metrics:",
        "    export:",
        "      prometheus:",
        "        enabled: true"
      ]),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 8. DOCKER ────────────────────────────────────────────
      h1("8. Docker Setup"),

      h2("8.1 Dockerfile"),
      codeBlock([
        "# Multi-stage build — keeps final image small",
        "FROM eclipse-temurin:21-jdk-alpine AS builder",
        "WORKDIR /app",
        "COPY pom.xml .",
        "COPY src ./src",
        "RUN ./mvnw package -DskipTests",
        "",
        "FROM eclipse-temurin:21-jre-alpine",
        "WORKDIR /app",
        "COPY --from=builder /app/target/*.jar app.jar",
        "EXPOSE 8080",
        "ENTRYPOINT [\"java\", \"-jar\", \"app.jar\"]"
      ]),

      h2("8.2 docker-compose.yml"),
      codeBlock([
        "version: '3.8'",
        "services:",
        "  postgres:",
        "    image: postgres:15",
        "    environment:",
        "      POSTGRES_USER: admin",
        "      POSTGRES_PASSWORD: password",
        "      POSTGRES_DB: jobqueue",
        "    ports: ['5432:5432']",
        "    volumes: [pgdata:/var/lib/postgresql/data]",
        "",
        "  api:",
        "    build: .",
        "    ports: ['8080:8080']",
        "    environment:",
        "      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/jobqueue",
        "    depends_on: [postgres]",
        "",
        "  worker-1:",
        "    build: .",
        "    environment:",
        "      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/jobqueue",
        "      WORKER_ID: worker-1",
        "      WORKER_MODE: true",
        "    depends_on: [postgres]",
        "",
        "  worker-2:",
        "    build: .",
        "    environment:",
        "      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/jobqueue",
        "      WORKER_ID: worker-2",
        "      WORKER_MODE: true",
        "    depends_on: [postgres]",
        "",
        "  prometheus:",
        "    image: prom/prometheus",
        "    volumes: ['./prometheus.yml:/etc/prometheus/prometheus.yml']",
        "    ports: ['9090:9090']",
        "",
        "  grafana:",
        "    image: grafana/grafana",
        "    ports: ['3000:3000']",
        "    environment:",
        "      GF_SECURITY_ADMIN_PASSWORD: admin",
        "",
        "volumes:",
        "  pgdata:"
      ]),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 9. BUILD PHASES ──────────────────────────────────────
      h1("9. Build Phases and Timeline"),
      sectionNote("Total estimated time: 12 weeks. Don't skip to the next phase until the current one is working end-to-end and you can explain every decision without looking at notes."),

      new Paragraph({ spacing: { before: 120 }, children: [new TextRun("")] }),
      threeColTable(
        ["Phase", "What to Build", "Done When"],
        [
          ["Phase 1 (Weeks 1-2)", "Spring Boot setup, Job entity, Flyway migrations, POST /jobs + GET /jobs, single-threaded worker with SKIP LOCKED", "Can enqueue a job and see it processed in logs"],
          ["Phase 2 (Weeks 3-4)", "ThreadPoolExecutor, multiple worker Docker containers, heartbeat, stale job sweeper, graceful shutdown", "3 workers running simultaneously, kill one and jobs recover"],
          ["Phase 3 (Weeks 5-7)", "Retry + exponential backoff + jitter, DLQ table and API, priority ordering, delayed jobs, scheduled jobs", "Failed job retries 3x then lands in DLQ, replay works"],
          ["Phase 4 (Weeks 8-9)", "Micrometer metrics, Prometheus endpoint, Grafana dashboard, structured JSON logging, stats API", "Grafana shows live queue depth and throughput chart"],
          ["Phase 5 (Weeks 10-12)", "Multi-stage Docker build, ECR push, ECS Fargate deployment, RDS setup, Secrets Manager, k6 load test", "App running on AWS, benchmark numbers recorded"]
        ]
      ),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 10. JOB HANDLERS ────────────────────────────────────
      h1("10. Job Handler Specifications"),
      p("Implement these four handlers to make the demo tangible. Each one tests a different system property."),

      h2("10.1 EmailJobHandler"),
      bullet("Payload: { to, subject, body }"),
      bullet("Simulates email sending — log the recipient and subject"),
      bullet("5% random failure rate — to demo retry mechanism in action"),
      bullet("Processing time: ~100ms"),
      bullet("Priority default: 5"),

      h2("10.2 ImageProcessingJobHandler"),
      bullet("Payload: { imageId, width, height, format }"),
      bullet("Simulates image resize — Thread.sleep(2000 to 3000ms)"),
      bullet("Tests concurrency — submit 10 of these and watch 5 workers process in parallel"),
      bullet("Priority default: 4"),

      h2("10.3 ReportGenerationJobHandler"),
      bullet("Payload: { reportType, userId, dateRange }"),
      bullet("Simulates PDF generation — Thread.sleep(1500ms)"),
      bullet("Priority: 8 (high) — always processed before lower priority jobs"),
      bullet("Use this to demo priority queue working correctly"),

      h2("10.4 DataSyncJobHandler"),
      bullet("Payload: { source, destination, batchSize }"),
      bullet("Simulates external API sync — Thread.sleep(500ms)"),
      bullet("Scheduled to run every 5 minutes via @Scheduled annotation"),
      bullet("Use this to demo recurring scheduled jobs"),

      h2("10.5 JobHandler Interface"),
      codeBlock([
        "public interface JobHandler {",
        "    String getJobType();",
        "    void handle(Job job) throws Exception;",
        "}",
        "",
        "// Register all handlers in a Map<String, JobHandler>",
        "// Worker looks up handler by job.getType() and calls handle(job)"
      ]),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 11. OBSERVABILITY ────────────────────────────────────
      h1("11. Observability Specification"),

      h2("11.1 Metrics to Implement"),
      twoColTable(
        ["Metric Name", "Description"],
        [
          ["jobs.enqueued.total", "Counter — incremented on every POST /api/jobs"],
          ["jobs.completed.total", "Counter — incremented on every COMPLETED transition"],
          ["jobs.failed.total", "Counter — incremented on every FAILED transition"],
          ["jobs.dlq.total", "Counter — incremented on every DLQ promotion"],
          ["jobs.processing.duration", "Timer — measures time from RUNNING to COMPLETED"],
          ["jobs.queue.depth", "Gauge — current count of PENDING jobs"],
          ["workers.active.count", "Gauge — number of workers with recent heartbeat"],
          ["jobs.retry.count", "Counter — tracks total retry attempts"]
        ]
      ),

      new Paragraph({ spacing: { before: 160 }, children: [new TextRun("")] }),
      h2("11.2 Grafana Dashboard Panels"),
      bullet("Queue depth over time — line chart, PENDING job count per minute"),
      bullet("Throughput — jobs completed per minute, last 1 hour"),
      bullet("Failure rate — percentage of jobs that failed, per job type"),
      bullet("DLQ size — current dead letter queue count with alert threshold line"),
      bullet("Active workers — gauge showing live worker count"),
      bullet("P95 job latency — 95th percentile processing duration per job type"),

      h2("11.3 Structured Logging"),
      sectionNote("Every log line must include job ID, job type, worker ID, and status. Use MDC (Mapped Diagnostic Context) to inject these automatically."),
      codeBlock([
        "{",
        "  \"timestamp\": \"2024-06-01T10:00:00.123Z\",",
        "  \"level\": \"INFO\",",
        "  \"message\": \"Job completed successfully\",",
        "  \"jobId\": \"550e8400-e29b-41d4-a716-446655440000\",",
        "  \"jobType\": \"EMAIL\",",
        "  \"workerId\": \"worker-1\",",
        "  \"durationMs\": 142,",
        "  \"attemptCount\": 1",
        "}"
      ]),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 12. TESTING ──────────────────────────────────────────
      h1("12. Testing Strategy"),

      h2("12.1 Integration Tests with Testcontainers"),
      bullet("Spin up real PostgreSQL in Docker for every test — no H2 in-memory shortcuts"),
      bullet("Test SKIP LOCKED: two threads race for same job, assert only one picks it up"),
      bullet("Test retry: handler that always fails, assert job reaches DLQ after max_attempts"),
      bullet("Test worker recovery: simulate dead worker, assert jobs are reclaimed"),
      bullet("Test priority: enqueue 5 jobs with different priorities, assert pickup order"),

      h2("12.2 Key Test Cases"),
      twoColTable(
        ["Test Case", "What It Proves"],
        [
          ["ConcurrencyTest.twoWorkersSameJob", "SKIP LOCKED prevents double-pickup"],
          ["RetryTest.maxAttemptsReached", "Failed job lands in DLQ correctly"],
          ["RecoveryTest.deadWorkerJobsReclaimed", "Sweeper correctly releases stuck jobs"],
          ["PriorityTest.highPriorityFirstPickup", "Priority ordering works as expected"],
          ["SchedulerTest.delayedJobNotPickedUpEarly", "run_at respected by workers"]
        ]
      ),

      new Paragraph({ spacing: { before: 160 }, children: [new TextRun("")] }),
      h2("12.3 Load Test with k6"),
      codeBlock([
        "// k6/load-test.js",
        "import http from 'k6/http';",
        "import { check } from 'k6';",
        "",
        "export let options = {",
        "  vus: 50,",
        "  duration: '60s',",
        "};",
        "",
        "export default function () {",
        "  let res = http.post('http://localhost:8080/api/jobs',",
        "    JSON.stringify({ type: 'EMAIL', payload: { to: 'test@test.com' } }),",
        "    { headers: { 'Content-Type': 'application/json' } }",
        "  );",
        "  check(res, { 'status is 201': (r) => r.status === 201 });",
        "}"
      ]),
      sectionNote("Run this test and record your numbers. These go on your resume: X jobs/min with Y workers at Z% error rate."),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 13. AWS DEPLOYMENT ───────────────────────────────────
      h1("13. AWS Deployment Guide"),
      sectionNote("Complete this phase only after the project runs perfectly on your local machine with docker-compose. Do not start AWS setup before Phase 4 is done."),

      h2("13.1 Deployment Architecture"),
      codeBlock([
        "  Internet",
        "     |",
        "  ALB (Application Load Balancer)",
        "     |",
        "  ECS Fargate — API Task (port 8080)",
        "     |",
        "  ECS Fargate — Worker Task x3 (auto-scales based on queue depth)",
        "     |",
        "  RDS PostgreSQL (Multi-AZ)",
        "     |",
        "  Secrets Manager (DB credentials)",
        "     |",
        "  CloudWatch (logs from all containers)"
      ]),

      h2("13.2 Step-by-Step Deployment"),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Create ECR repository, build Docker image, push", font: "Arial", size: 22 })] }),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Create RDS PostgreSQL instance in free tier, note endpoint", font: "Arial", size: 22 })] }),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Store DB credentials in Secrets Manager", font: "Arial", size: 22 })] }),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Create ECS Cluster — Fargate launch type", font: "Arial", size: 22 })] }),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Create Task Definition for API (512 CPU, 1024 MB) — references ECR image", font: "Arial", size: 22 })] }),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Create Task Definition for Worker — same image, WORKER_MODE=true env var", font: "Arial", size: 22 })] }),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Create ECS Service for API — 1 desired task, behind ALB", font: "Arial", size: 22 })] }),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Create ECS Service for Worker — auto-scaling policy on custom CloudWatch metric (queue depth)", font: "Arial", size: 22 })] }),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Run Flyway migrations against RDS on first deploy", font: "Arial", size: 22 })] }),
      new Paragraph({ numbering: { reference: "numbered", level: 0 }, spacing: { before: 40, after: 40 }, children: [new TextRun({ text: "Run k6 load test against ALB endpoint, record final benchmark numbers", font: "Arial", size: 22 })] }),

      new Paragraph({ children: [new PageBreak()] }),

      // ─── 14. INTERVIEW ANSWERS ────────────────────────────────
      h1("14. Interview Q&A Cheat Sheet"),
      sectionNote("Study the question. Close this document. Answer out loud in your own words. If you can't, go back and understand that part of the project more deeply."),

      h2("Q: How do you prevent two workers from picking the same job?"),
      p("PostgreSQL's SELECT FOR UPDATE SKIP LOCKED. FOR UPDATE places a row-level lock on the selected row. SKIP LOCKED means any other transaction that tries to lock the same row will skip it rather than waiting. So each worker atomically grabs its own exclusive job with zero application-level coordination or distributed locking needed."),

      h2("Q: What happens if a worker crashes mid-job?"),
      p("Every worker updates its last_heartbeat timestamp every 10 seconds. A background sweeper runs every 30 seconds and finds workers where last_heartbeat is older than 30 seconds — those are declared dead. All RUNNING jobs owned by those workers get reset to PENDING status and picked up by healthy workers. Zero data loss, zero manual intervention."),

      h2("Q: Why exponential backoff AND jitter?"),
      p("Exponential backoff prevents hammering a failing service — delay doubles each attempt giving the dependency time to recover. Jitter is the critical addition: without it, if 1000 jobs fail simultaneously they all retry at the same time creating a thundering herd that overwhelms the service again. Random jitter spreads retries across a time window, smoothing the load."),

      h2("Q: Why PostgreSQL as the queue instead of Kafka or RabbitMQ?"),
      p("Deliberate architectural choice. PostgreSQL with SKIP LOCKED handles thousands of jobs per second reliably, requires no extra infrastructure, gives ACID guarantees, and lets you query job state trivially. Kafka is the right choice at millions of events per second with many consumers — overkill here. This is also how Sidekiq, Oban, and Que work. Understanding the fundamentals matters more than using a message broker as a black box."),

      h2("Q: How would you scale this to 10x load?"),
      p("Horizontal scaling of workers — ECS auto-scaling adds containers when PENDING job count crosses threshold. SKIP LOCKED scales linearly with worker count. Database becomes the bottleneck at very high scale — partition the jobs table by status, use read replicas for analytics queries, consider archiving completed jobs. At extreme scale, swap PostgreSQL queue for SQS but keep the same worker architecture."),

      h2("Q: How did you handle priority without starving low-priority jobs?"),
      p("Workers order by priority DESC, created_at ASC. High priority jobs go first. But low priority jobs waiting longer than 5 minutes get their priority bumped by 1 — this is priority aging. It ensures even the lowest priority job eventually gets processed, just later than higher priority ones."),

      divider(),

      // ─── 15. RESUME LINE ─────────────────────────────────────
      h1("15. Resume Description"),

      h2("One Line"),
      sectionNote("Distributed background job processing system in Java and Spring Boot — 1000+ jobs/min across 5 worker nodes with priority scheduling, exponential backoff retry, dead letter queue, and auto-scaling on AWS ECS Fargate."),

      h2("Full Description (for resume / placement form)"),
      p("Designed and built a distributed job processing system from scratch in Java 21 and Spring Boot 3.2, backed by PostgreSQL 15. Implemented SELECT FOR UPDATE SKIP LOCKED for safe concurrent job pickup across multiple worker nodes without race conditions or distributed locks. Built retry mechanism with exponential backoff and jitter, dead letter queue for unrecoverable jobs, priority-based scheduling with starvation prevention, and worker heartbeat system for automatic failure recovery. Instrumented with Micrometer + Prometheus, visualised on Grafana. Containerised with Docker, deployed on AWS ECS Fargate with auto-scaling workers and RDS PostgreSQL. Benchmarked at 1000+ jobs/min under load."),

      h2("Tech Stack Line"),
      p("Java 21 | Spring Boot 3.2 | PostgreSQL 15 | Docker | AWS ECS Fargate | AWS RDS | Micrometer | Prometheus | Grafana | Flyway | Testcontainers | k6"),

    ]
  }]
});

Packer.toBuffer(doc).then(buffer => {
  fs.writeFileSync('/mnt/user-data/outputs/Job_Queue_PRD.docx', buffer);
  console.log('Done');
});