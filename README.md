# TraceNest

**API Monitoring, Webhook Debugging & API Testing Platform**

TraceNest is a backend-focused platform built with Java and Spring Boot to monitor API availability, inspect incoming webhooks, replay webhook events, and test HTTP APIs.

The project focuses on backend engineering concepts such as scheduled monitoring, incident management, JWT authentication, secure API execution, database persistence, and containerized deployment.

## Key Features

### API Monitoring
- Register and manage API monitors.
- Scheduled health checks.
- Track response status and latency.
- Monitor uptime and availability.
- Automatically detect monitoring failures.

### Incident Management
- Generate incidents when monitored APIs fail.
- Track incident lifecycle and status.
- Associate incidents with monitored endpoints.

### Webhook Inspector
- Create webhook endpoints.
- Receive and inspect incoming webhook events.
- Store event payloads and request metadata.
- Replay previously received webhook events.

### API Testing Client
- Execute HTTP requests.
- Support common HTTP methods.
- Manage request headers and request bodies.
- Save requests and organize them into collections.
- Use environments and variables.
- Store API execution history.

### Dashboard and Analytics
- Monitor overall system status.
- View API availability and response metrics.
- Access monitoring and incident summaries.

### Security
- JWT-based authentication.
- BCrypt password hashing.
- Stateless Spring Security configuration.
- Request validation and URL safety checks.
- Rate limiting.
- Owner-scoped data access.

## Technology Stack

| Category | Technology |
|---|---|
| Language | Java 17 |
| Backend Framework | Spring Boot 4.2.0 |
| Security | Spring Security |
| Authentication | JWT |
| Database | PostgreSQL |
| ORM | Spring Data JPA / Hibernate |
| Database Migrations | Flyway |
| API Documentation | SpringDoc OpenAPI |
| Build Tool | Maven |
| Containerization | Docker |
| Orchestration | Docker Compose |
| Backend Hosting | Render |
| Managed Database Hosting | Neon PostgreSQL |
| Source Control | Git / GitHub |

## Architecture

TraceNest follows a layered backend architecture:

- **Controller Layer:** Handles HTTP requests and responses.
- **Service Layer:** Contains application and business logic.
- **Repository Layer:** Handles database operations.
- **Entity Layer:** Defines persistent database models.
- **DTO Layer:** Controls request and response data structures.
- **Security Layer:** Handles authentication and authorization.
- **Configuration Layer:** Centralizes application configuration.
- **Scheduler Layer:** Executes periodic API monitoring tasks.

The backend currently follows a modular monolith architecture. Feature responsibilities are separated into packages while running as one Spring Boot application.

## Project Structure

```text
TraceNest/
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/
│   │   │   │   └── com/tracenest/backend/
│   │   │   └── resources/
│   │   └── test/
│   ├── Dockerfile
│   └── pom.xml
├── documentation/
│   └── backend/
│       ├── 01-backend-architecture-and-package-structure.md
│       ├── 02-application-foundation-and-request-lifecycle.md
│       ├── 03-database-entities-relationships-and-flyway.md
│       ├── 04-authentication-and-jwt-security.md
│       ├── 05-api-monitoring-module.md
│       ├── 06-webhook-inspector-and-replay.md
│       ├── 07-api-testing-client-collections-and-environments.md
│       ├── 08-incident-management-and-in-app-notifications.md
│       ├── 09-dashboard-analytics-and-reporting.md
│       ├── 10-cross-cutting-engineering-error-handling-and-logging.md
│       ├── 11-architecture-decisions-tradeoffs-and-limitations.md
│       └── 12-complete-backend-flow-and-deployment-readiness.md
├── docker-compose.yml
├── docker-compose.prod.yml
├── .env.prod.example
└── README.md
```

## Running Locally

### Prerequisites

- Java 17
- Docker Desktop
- Docker Compose

### 1. Clone the repository

```bash
git clone <YOUR_REPOSITORY_URL>
cd TraceNest
```

### 2. Configure environment variables

Create a `.env` file in the project root using the required configuration.

Example:

```dotenv
DB_PASSWORD=your_database_password
DB_URL=jdbc:postgresql://postgres:5432/tracenest
DB_USERNAME=tracenest
JWT_SECRET=your_base64_encoded_256_bit_secret
JWT_EXPIRATION_MS=86400000
WEBHOOK_BASE_URL=http://localhost:8080/api/webhooks/
```

Use strong, unique secrets. Never commit real environment files or credentials.

### 3. Start the application

```bash
docker compose up -d --build
```

### 4. Verify container status

```bash
docker compose ps
```

### 5. Check application health

```text
http://localhost:8080/actuator/health
```

Readiness endpoint:

```text
http://localhost:8080/actuator/health/readiness
```

## Production Deployment

TraceNest is deployed using free-tier cloud infrastructure.

### Deployment Architecture

| Component | Platform | Responsibility |
|---|---|---|
| Backend application | Render | Hosts the Spring Boot Docker application |
| Database | Neon PostgreSQL | Managed cloud PostgreSQL database |
| Database migrations | Flyway | Initializes and manages database schema |
| Containerization | Docker | Packages the backend application |
| Source control | GitHub | Stores source code and integrates with Render deployment |

### Live Backend

**Production URL:** https://tracenest.onrender.com

**Health endpoint:** https://tracenest.onrender.com/actuator/health

### Production Environment Configuration

The application runs with the Spring Boot `prod` profile.

Production environment variables are configured through the Render dashboard rather than committed to the repository.

| Environment Variable | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE` | Activates the production profile |
| `DB_URL` | Neon PostgreSQL JDBC connection URL |
| `DB_USERNAME` | Database username |
| `DB_PASSWORD` | Database password |
| `JWT_SECRET` | JWT signing secret |
| `JWT_EXPIRATION_MS` | JWT expiration duration |
| `WEBHOOK_BASE_URL` | Public webhook receiver base URL |

**Security:** Production credentials and signing secrets are kept outside the Git repository. Never commit real `.env` files or expose database credentials.

### Database Configuration

- PostgreSQL is hosted on Neon.
- Flyway manages database schema migrations.
- The initial database schema is defined in `V1__initial_schema.sql`.
- Hibernate uses `ddl-auto=validate` to validate the database schema instead of automatically modifying it.
- Database credentials are supplied through environment variables.
- The production database was successfully initialized with all 12 application tables and the Flyway schema history table.

### Deployment Workflow

1. Development changes are committed and pushed to the GitHub `main` branch.
2. Render detects repository changes.
3. Render builds the backend Docker image.
4. The application starts using the production Spring profile.
5. Flyway checks and applies pending database migrations.
6. Hibernate validates the database schema.
7. The application starts and becomes accessible through its public Render URL.

### Free-Tier Limitations

The current deployment uses free-tier services for portfolio demonstration purposes.

- Render Free services can spin down after inactivity.
- The first request after a spin-down may take longer while the application starts.
- Scheduled API monitoring is not guaranteed to execute continuously while the backend is asleep.
- Free-tier compute resources may affect performance.
- Neon Free has storage and usage limits.

This deployment demonstrates cloud hosting, Docker-based deployment, managed database integration, and backend application configuration. It is not intended to guarantee uninterrupted monitoring or enterprise-level availability.

## API Documentation

When running with the default local profile:

```text
http://localhost:8080/swagger-ui/index.html
```

OpenAPI specification:

```text
http://localhost:8080/v3/api-docs
```

The production profile disables Swagger UI and OpenAPI endpoints.

## Technical Documentation

Detailed backend documentation is available in:

`documentation/backend/`

The documentation covers:

- Backend architecture and package structure.
- Application startup and request lifecycle.
- Database entities and Flyway migrations.
- Authentication, JWT, and security.
- API monitoring engine.
- Webhook inspection and replay.
- API testing and collections.
- Incident management.
- Dashboard and analytics.
- Error handling and logging.
- Architecture decisions and trade-offs.
- End-to-end execution and deployment readiness.

## Engineering Focus

This project demonstrates practical backend engineering concepts:

- Layered architecture and separation of concerns.
- Scheduled background processing.
- Secure REST API development.
- Database schema management.
- HTTP client execution and request validation.
- Event inspection and replay.
- Containerized application deployment.
- Cloud database integration.
- Environment-based configuration and secret management.
- Operational health checks and readiness probes.

## Project Status

**Backend implementation and production deployment completed.**

- Spring Boot backend successfully deployed on Render.
- Neon PostgreSQL successfully connected.
- Docker-based application deployment configured.
- Flyway database migration executed successfully.
- All 13 database tables verified in the production database.
- Hibernate schema validation successful.
- Production registration and login APIs verified.
- JWT authentication and protected API access verified.
- Production Swagger and OpenAPI endpoints disabled.

The current deployment is intended for portfolio demonstration and experimentation within free-tier resource limits.

## Author

Developed as a backend engineering portfolio project.