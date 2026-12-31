# ApplyJobs

**Website:** [applyflow-site.vercel.app](https://applyflow-site.vercel.app/)  
**Chrome Extension:** [Install on Chrome Web Store](https://chromewebstore.google.com/detail/applyjobs/akdpagdaeienmigblfhddmabdckinmhj?authuser=0&hl=en)

Event-driven job application tracker combining a Chrome extension with Spring Boot microservices, Apache Kafka, and a Python/LangGraph AI worker for resume parsing, job extraction, and resume-to-job matching.

## Overview

ApplyJobs captures job postings in one click, parses PDF/DOCX resumes and job descriptions asynchronously, scores skill alignment, and tracks applications across the hiring pipeline.

For a low-user MVP, a modular monolith is the simpler engineering choice. ApplyJobs deliberately uses an event-driven microservices architecture to isolate slow, failure-prone LLM workloads behind durable queues and to practice distributed systems patterns in production.

## Architecture

All external traffic enters through a TLS-terminating reverse proxy into a single API Gateway. Internal service routes (including wallet credit reservation endpoints under `/internal/v1/wallet/**`) are unmapped at the gateway and reachable only on the private Docker bridge network.

```text
Chrome Extension / Web Dashboard / Razorpay Webhooks
                        |
                  HTTPS (443)
                        v
            Caddy / Nginx Reverse Proxy
                        |
                 127.0.0.1:8080
                        v
┌─────────────── App Node (m7i-flex.large · Private Docker Net) ───────────────┐
│                                                                              │
│                         api-gateway (:8080)                                  │
│                  JWT Auth · Routing · CORS · Isolation                       │
│     ┌───────────┬────────────┬───────────┬────────────┬───────────┐          │
│     v           v            v           v            v           |          │
│  identity    profile        job      analytics     billing        |          │
│  (:8081)     (:8082)      (:8083)     (:8084)      (:8085)        |          │
│     |           |            |           ^            ^           |          │
│     |   (Sync HTTP: profile lookups, credit reserve, decrements)  |          │
│     +-----------+------------+-----------+------------+           |          │
│                 | (Async Kafka)                                   |          │
│                 v                                                 |          │
│        Apache Kafka 3.9 (KRaft Single-Broker · :9092)             |          │
│                 ^                                                 |          │
│                 v                                                 |          │
│       ai-service (Python · LangGraph · No HTTP Server)            |          │
└─────────────────────────┬───────────────────────┬─────────────────┘          │
                          │ MySQL (3306 · SSL)    │ S3 API (9000)              │
                          │ Restricted to App EIP │ Restricted to App EIP      │
                          v                       v                            │
┌───────────────────────── Data Node (t3.small) ───────────────────────────────┐
│   MySQL 8.4 (5 isolated schemas)        MinIO Object Store (resume-bucket)   │
└──────────────────────────────────────────────────────────────────────────────┘
```

### Services

| Service | Stack | Responsibility |
| :--- | :--- | :--- |
| `api-gateway` | Spring Boot WebFlux | Single external entry point, JWT validation, routing, CORS; blocks `/internal/v1/**` |
| `identity-service` | Spring Boot | Registration, email OTP verification, login, JWT issuance, account lifecycle events |
| `profile-service` | Spring Boot | Resume uploads, SHA-256 deduplication, MinIO storage, candidate profiles |
| `job-service` | Spring Boot | Job capture, URL normalization, saved jobs, comparisons, application pipeline, outbox |
| `analytics-service` | Spring Boot | Dashboard read models, company/location/skill summaries, funnel metrics |
| `billing-service` | Spring Boot | Credit wallet, atomic reservations/releases, Razorpay orders and webhooks |
| `ai-service` | Python 3.12, LangGraph | Kafka consumer worker for resume parsing, JD extraction, and skill matching |

### Communication & Reliability Patterns

* **Sync HTTP:** Used when the caller needs an immediate response—reserving wallet credits before launching an AI task, fetching candidate profiles during comparison, or decrementing analytics counters on delete.
* **Async Kafka (KRaft):** Decouples multi-second AI workflows (`resume.processing.*`, `job.extraction.*`, `job.comparison.*`) and domain lifecycle events (`identity.user.*`, `application.*`) from user-facing API threads.
* **Transactional Outbox:** Ensures database state changes and outgoing Kafka events in `job-service` stay consistent if the broker is temporarily unavailable.
* **Idempotent Consumers:** Every event uses a versioned envelope (`eventId`, `eventType`, `timestamp`, `version`, `correlationId`) deduplicated against a processed-events table in MySQL.
* **Dead Letter Topics (DLTs):** Routes unrecoverable deserialization or validation errors out of consumer groups after bounded retries so poison messages never stall processing.
* **Database-per-Service:** Each service owns its own logical schema (`identity`, `profile`, `job`, `analytics`, `billing`) with zero cross-DB joins, co-located on a single MySQL 8.4 instance to keep infrastructure lean.

## Tech Stack

* **Client:** Google Chrome Extension (MV3), Hosted Checkout Page
* **Backend:** Java 21, Spring Boot, Spring WebFlux
* **AI Worker:** Python 3.12, LangGraph, OpenAI API
* **Messaging:** Apache Kafka 3.9 (KRaft single-broker)
* **Storage:** MySQL 8.4, MinIO (S3-compatible)
* **Payments & Email:** Razorpay, SMTP (Brevo)
* **Deployment:** Docker, Docker Compose V2, Caddy / Nginx, AWS EC2 (2-node split)

## Credit Model

| Plan / Operation | Price | Credits |
| :--- | :--- | :--- |
| Starter | Free | 50 / month |
| Plus pack | ₹19 one-time | 500 |
| Pro pack | ₹49 one-time | 1,500 |
| Resume extraction | — | 10 |
| Job extraction | — | — |
| Resume-to-job comparison | — | 15 |

Monthly free credits reset each cycle; purchased credits do not expire. Credits reserved for failed AI tasks are automatically released back to the user's wallet.

## Local Setup

### Prerequisites

* Docker & Docker Compose V2
* 4 GB RAM minimum (8 GB+ recommended for the full stack)
* API credentials for OpenAI, SMTP, and Razorpay (if testing payment flows)

### Directory Layout

```text
ApplyJobs/
├── docker-compose.yml
├── .env
├── infra/mysql/init/01-init-databases.sh
├── api-gateway/
├── identity-service/
├── profile-service/
├── job-service/
├── analytics-service/
├── billing-service/
└── ai-service/
```

### 1. Configure Environment

Create `.env` alongside `docker-compose.yml` (never commit secrets to version control):

```dotenv
# MySQL
MYSQL_ROOT_PASSWORD=change_me
MYSQL_APP_USER=ApplyJobs_app
MYSQL_APP_PASSWORD=change_me

# MinIO
MINIO_ACCESS_KEY=change_me
MINIO_SECRET_KEY=change_me
MINIO_BUCKET_NAME=resume-bucket

# Auth
JWT_SECRET_KEY=change_me_at_least_32_chars
OTP_SECRET_PEPPER=change_me

# SMTP
MAIL_HOST=smtp-relay.brevo.com
MAIL_PORT=587
MAIL_USERNAME=your_mail_username
MAIL_PASSWORD=change_me

# AI Provider
OPENAI_API_KEY=your_api_key
OPENAI_MODEL=your_configured_model

# Razorpay (optional for local testing)
RAZORPAY_KEY_ID=your_key_id
RAZORPAY_KEY_SECRET=your_key_secret
RAZORPAY_WEBHOOK_SECRET=your_webhook_secret
```

### 2. Run the Stack

```bash
chmod +x infra/mysql/init/01-init-databases.sh

# Start infrastructure
docker compose up -d mysql kafka minio

# Start application services
docker compose up -d identity-service billing-service analytics-service
docker compose up -d profile-service job-service api-gateway ai-service
```

### 3. Verify

```bash
docker compose ps
curl http://localhost:8080/api/v1/billing/packages
docker compose logs -f api-gateway job-service ai-service
```

## Production Notes

The deployed stack runs on a two-node AWS EC2 split to avoid free-tier PaaS cold-start timeouts and keep internal traffic off the public internet:

* **Data Node (`t3.small`):** Runs MySQL 8.4 and MinIO. Security groups restrict ports `3306` and `9000` strictly to the App Node's Elastic IP.
* **App Node (`m7i-flex.large`):** Runs Kafka, the API Gateway, all 5 Spring Boot services, and the Python AI worker on a single private Docker bridge network, fronted by Caddy for automatic TLS.

Example `Caddyfile`:

```caddyfile
api.example.com {
    reverse_proxy 127.0.0.1:8080
}
```

## Author

**Mohit Bansal** — [GitHub](https://github.com/WorkMohit17) · [LinkedIn](https://www.linkedin.com/in/workmohit17/) · workmohit17@gmail.com
