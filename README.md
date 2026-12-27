# ApplyJobs

**A job application tracker with one-click job capture, resume parsing,
and AI-powered job matching.**

ApplyFlow helps job seekers organize opportunities, understand how well
their resumes match job requirements, and track applications from one
place. It combines a Chrome extension with an event-driven backend built
around Spring Boot microservices and a Python-based AI worker.

## Features

-   **One-click job capture:** Save job postings from the browser
    without manually copying details into a spreadsheet.
-   **Job detail extraction:** Process captured job descriptions and
    extract structured information such as company, title, location,
    employment type, experience range, salary, and skills.
-   **Resume parsing:** Upload PDF or DOCX resumes and extract
    structured candidate information, including skills, experience,
    education, projects, and certifications.
-   **Resume versioning:** Keep multiple resume versions and use SHA-256
    hashing to identify duplicate uploads.
-   **AI job matching:** Compare a selected resume with a saved job to
    identify matching, partial, and missing skills, along with
    suggestions for improving the application.
-   **Application tracking:** Track each opportunity through `SAVED`,
    `APPLIED`, `INTERVIEWING`, `OFFER`, and `REJECTED` stages.
-   **Resume-to-application association:** Keep track of the resume
    version selected for an application.
-   **Analytics:** View application activity and summaries of saved
    jobs, companies, locations, and skill requirements.
-   **Credit-based usage:** Use monthly free credits or purchase
    additional credit packs. Credits reserved for failed AI tasks are
    released.

## Architecture

ApplyFlow uses REST APIs for synchronous operations and Apache Kafka for
asynchronous processing. The Chrome extension communicates with the API
gateway; backend services handle identity, profiles, jobs, analytics,
and billing. A Python worker consumes Kafka events and runs AI
workflows.

``` text
                    Chrome Extension
                           |
                           v
                    API Gateway
                           |
       +-------------------+-------------------+
       |          |        |        |           |
       v          v        v        v           v
   Identity    Profile    Job    Analytics   Billing
   Service     Service  Service   Service    Service
       |          |        |        |           |
       +----------+--------+--------+-----------+
                           |
                      Apache Kafka
                           |
                           v
                     AI Worker
                   Python + LangGraph
                           |
                           v
                  LLM / MinIO / Profile API
```

### Services

  -----------------------------------------------------------------------
  Service                 Technology              Responsibility
  ----------------------- ----------------------- -----------------------
  `api-gateway`           Spring Boot WebFlux     External entry point,
                                                  request routing, JWT
                                                  validation, and CORS

  `identity-service`      Spring Boot             Registration, email OTP
                                                  verification, login,
                                                  JWT issuance, and
                                                  account management

  `profile-service`       Spring Boot             Resume uploads, file
                                                  storage, duplicate
                                                  detection, and
                                                  candidate profiles

  `job-service`           Spring Boot             Job capture, URL
                                                  normalization, saved
                                                  jobs, comparisons, and
                                                  application tracking

  `analytics-service`     Spring Boot             Dashboard summaries and
                                                  job/application
                                                  analytics

  `billing-service`       Spring Boot             Credit wallet, credit
                                                  reservations, payment
                                                  orders, and payment
                                                  webhooks

  `ai-service`            Python, LangGraph       Asynchronous resume
                                                  extraction, job
                                                  extraction, and
                                                  resume-to-job
                                                  comparison
  -----------------------------------------------------------------------

### Infrastructure

-   **MySQL 8.4:** Persistent data storage, with separate schemas for
    the backend services.
-   **Apache Kafka 3.9 (KRaft):** Event transport between services and
    asynchronous AI workflows.
-   **MinIO:** S3-compatible object storage for uploaded resumes.
-   **Docker Compose:** Local and single-host service orchestration.
-   **Caddy / Nginx:** Optional reverse proxy and HTTPS termination for
    deployment.

### AI workflows

The AI worker processes events for three workflows:

1.  **Profile extraction:** Extract structured candidate information
    from an uploaded resume.
2.  **Job extraction:** Convert captured job posting content into
    structured job data.
3.  **Job comparison:** Compare a candidate profile or selected resume
    with a job and return matching skills, skill gaps, and suggestions.

Processing is asynchronous so that longer-running AI tasks do not block
the user-facing API requests.

## Technology Stack

  Area                Technologies
  ------------------- ---------------------------------------
  Browser extension   Google Chrome Extension
  Backend             Java, Spring Boot, Spring WebFlux
  AI processing       Python 3.12, LangGraph, LLM provider
  Communication       REST, Apache Kafka
  Database            MySQL 8.4
  Object storage      MinIO
  Payments            Razorpay
  Deployment          Docker, Docker Compose, Caddy / Nginx

## Credit Model

The configured credit model is:

  Plan / Operation                     Price        Credits
  -------------------------- --------------- --------------
  Starter                               Free   50 per month
  Plus pack                     ₹99 one-time            500
  Pro pack                     ₹249 one-time          1,500
  Resume extraction                      ---             10
  Job extraction                         ---             10
  Resume-to-job comparison               ---             15

Monthly free credits reset monthly. Purchased credits do not expire. The
billing service reserves credits for chargeable tasks and releases them
if processing fails.

> Prices and credit allocations are configuration-dependent and may
> change between deployments.

## Getting Started

### Prerequisites

-   Docker
-   Docker Compose V2
-   At least 4 GB RAM; 8 GB or more is recommended for running the
    complete stack locally
-   Credentials for the configured LLM provider
-   SMTP credentials for email OTP delivery
-   Razorpay credentials if testing payment flows

### Repository structure

The deployment repository is expected to contain the following services
and infrastructure files:

``` text
applyflow/
├── docker-compose.yml
├── .env
├── infra/
│   └── mysql/
│       └── init/
│           └── 01-init-databases.sh
├── api-gateway/
├── identity-service/
├── profile-service/
├── job-service/
├── analytics-service/
├── billing-service/
└── ai-service/
```

### 1. Configure environment variables

Create a `.env` file in the directory containing `docker-compose.yml`.
Add the variables required by your Compose configuration and services.

Typical configuration includes:

``` dotenv
# MySQL
MYSQL_ROOT_PASSWORD=change_me
MYSQL_APP_USER=applyflow_app
MYSQL_APP_PASSWORD=change_me

# MinIO
MINIO_ACCESS_KEY=change_me
MINIO_SECRET_KEY=change_me
MINIO_BUCKET_NAME=resume-bucket

# Authentication
JWT_SECRET_KEY=change_me
OTP_SECRET_PEPPER=change_me

# SMTP / OTP email
MAIL_HOST=smtp.example.com
MAIL_PORT=587
MAIL_USERNAME=your_mail_username
MAIL_PASSWORD=change_me

# AI provider
OPENAI_API_KEY=your_api_key
OPENAI_MODEL=your_configured_model

# Razorpay (required only when testing payment flows)
RAZORPAY_KEY_ID=your_key_id
RAZORPAY_KEY_SECRET=your_key_secret
RAZORPAY_WEBHOOK_SECRET=your_webhook_secret
```

The variable names above are representative. Check each service's
configuration and `docker-compose.yml` for the exact variables required
by your checkout.

**Do not commit `.env` files, API keys, passwords, or production secrets
to version control.**

### 2. Prepare the MySQL initialization script

On Linux or macOS, make the initialization script executable:

``` bash
chmod +x infra/mysql/init/01-init-databases.sh
```

### 3. Build and start the services

Start the infrastructure first:

``` bash
docker compose up -d mysql kafka minio
```

Then start the application services:

``` bash
docker compose up -d identity-service billing-service analytics-service
docker compose up -d profile-service job-service api-gateway ai-service
```

If your Compose file uses different service names, use the names defined
in that file.

### 4. Check service status

``` bash
docker compose ps
```

If the billing packages endpoint is enabled in your deployment, you can
check the API gateway with:

``` bash
curl http://localhost:8080/api/v1/billing/packages
```

For startup or processing issues, inspect the relevant service logs:

``` bash
docker compose logs -f api-gateway
docker compose logs -f job-service
docker compose logs -f ai-service
```

## Production Deployment Notes

For a production deployment:

-   Expose the API gateway through a reverse proxy; keep internal
    services, Kafka, MySQL, and MinIO private.
-   Configure HTTPS and restrict inbound firewall rules to the ports
    required by your deployment.
-   Store secrets in a secure secrets manager or deployment environment,
    not in the repository.
-   Configure persistent volumes and backups for MySQL and resume object
    storage.
-   Set up monitoring and centralized logs for API services, Kafka
    consumers, and AI workflow failures.
-   Configure and verify Razorpay webhook URLs and signatures before
    enabling live payments.

Example Caddy configuration:

``` caddyfile
api.example.com {
    reverse_proxy 127.0.0.1:8080
}
```

This assumes the API gateway is bound to `127.0.0.1:8080` on the host.

## Application Workflow

A typical user workflow is:

1.  Create an account and verify the email address.
2.  Upload one or more resumes.
3.  Capture a job posting from the Chrome extension.
4.  Review the extracted job details.
5.  Compare a selected resume with the job description.
6.  Review the match result and skill gaps.
7.  Track the application as its status changes.

## Project Status and Scope

ApplyFlow is designed around automated job capture, structured resume
and job data, AI-assisted matching, and application tracking. Actual
availability of features depends on the deployed extension, backend
services, configured AI provider, and payment credentials.

## Author

**Mohit Bansal**

-   GitHub: [WorkMohit17](https://github.com/WorkMohit17)
-   LinkedIn: [workmohit17](https://www.linkedin.com/in/workmohit17/)
-   Email: <workmohit17@gmail.com>

------------------------------------------------------------------------

If you find a bug or want to suggest an improvement, open an issue in
the repository.
