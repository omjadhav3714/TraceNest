
# TraceNest Backend — Document 12
# Complete Backend Execution Flow, Deployment Readiness and Docker Preparation

**Technology Stack:** Java 17, Spring Boot 4.2.0, Maven, PostgreSQL 17, Spring Data JPA, Spring Security, JWT, Flyway, Apache HttpClient 5, Docker

---

# 1. Purpose of This Document

This document brings the entire TraceNest backend together.

The previous documents covered individual modules, database design, authentication, monitoring, webhooks, API testing, incidents, notifications, analytics and architectural decisions.

This document explains how all these components work together when the application is running.

It covers:

1. Complete backend architecture.
2. Application startup lifecycle.
3. Incoming HTTP request lifecycle.
4. Authentication and authorization flow.
5. Database interaction flow.
6. API monitoring execution flow.
7. Webhook ingestion and replay flow.
8. API testing execution flow.
9. Incident and notification flow.
10. Analytics and reporting flow.
11. Error handling and logging.
12. Configuration and environment variables.
13. Current local development environment.
14. Deployment readiness.
15. Docker preparation.
16. Final pre-deployment checklist.

The purpose is to have one document that explains the complete backend from application startup to request processing and background execution.

---

# 2. Complete TraceNest Backend Architecture

TraceNest is a modular monolithic Spring Boot application.

All backend modules run inside one Spring Boot process and share the same PostgreSQL database.

```text
                         CLIENT APPLICATIONS
                                  |
                                  |
                         HTTP / HTTPS Requests
                                  |
                                  v
                       SPRING BOOT APPLICATION
                                  |
                +-----------------+-----------------+
                |                 |                 |
                v                 v                 v
          Authentication     API Monitoring      Webhooks
                |                 |                 |
                v                 v                 v
           AuthService       MonitorService    WebhookServices
                                  |                 |
                                  v                 v
                           MonitoringEngine    WebhookReceiver
                                  |                 |
                                  v                 v
                           IncidentService     WebhookEventService
                                  |                 |
                                  v                 v
                         NotificationService  WebhookReplayService
                |                 |                 |
                +-----------------+-----------------+
                                  |
                +-----------------+-----------------+
                |                 |                 |
                v                 v                 v
           API Testing        Analytics         Dashboard
                |                 |                 |
                v                 v                 v
          TestingService     AnalyticsService   DashboardService
                |                 |                 |
                +-----------------+-----------------+
                                  |
                                  v
                              REPOSITORIES
                                  |
                                  v
                              JPA / SQL
                                  |
                                  v
                              POSTGRESQL
```

Shared infrastructure supports the modules:

- Spring Security.
- JWT authentication.
- BCrypt password hashing.
- Validation.
- Global exception handling.
- Logging.
- Flyway migrations.
- URL safety validation.
- Outbound HTTP client configuration.
- Rate limiting.
- OpenAPI documentation.

---

# 3. Application Startup Lifecycle

Before TraceNest can process requests, Spring Boot must initialize the application.

The startup process can be understood in the following stages.

## Stage 1 — Main Application Entry Point

The application starts from:

```java
BackendApplication.java
```

The main method invokes:

```java
SpringApplication.run(
    BackendApplication.class,
    args
);
```

This starts the Spring Boot application.

Spring Boot creates and initializes the application context.

## Stage 2 — Component Scanning

Spring scans the application packages for components.

Examples include:

```java
@RestController
@Service
@Repository
@Component
@Configuration
```

The discovered classes are registered as Spring-managed beans.

This allows Spring to manage object creation and dependency injection.

## Stage 3 — Configuration Loading

Spring Boot loads application configuration from:

```text
src/main/resources/application.properties
```

It also resolves environment-variable placeholders.

Examples:

```properties
spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/tracenest}
spring.datasource.username=${DB_USERNAME:tracenest}
spring.datasource.password=${DB_PASSWORD}

tracenest.jwt.secret=${JWT_SECRET}
tracenest.jwt.expiration-ms=${JWT_EXPIRATION_MS:86400000}
```

Environment variables can override default values.

Sensitive values such as database passwords and JWT secrets should be supplied through the runtime environment rather than committed to source control.

## Stage 4 — Database Connection Initialization

Spring Boot configures the datasource.

The application uses:

- PostgreSQL.
- HikariCP connection pooling.
- Spring Data JPA.
- Hibernate.

The datasource establishes database connectivity.

If the database is unavailable or the credentials are invalid, application startup can fail.

## Stage 5 — Flyway Migration

Flyway checks the database migration history.

The initial schema migration is:

```text
src/main/resources/db/migration/
    V1__initial_schema.sql
```

Flyway compares available migrations with the database migration history.

Pending migrations are applied according to Flyway's versioning rules.

The database maintains a table named:

```text
flyway_schema_history
```

This records migration execution.

## Stage 6 — Hibernate Validation

Hibernate uses:

```properties
spring.jpa.hibernate.ddl-auto=validate
```

It validates whether entity mappings are compatible with the database schema.

Hibernate does not automatically create or update the schema.

Flyway owns schema evolution.

## Stage 7 — Security and Infrastructure Initialization

Spring initializes configured security filters, authentication services and other infrastructure beans.

Examples:

- SecurityConfig.
- JwtAuthenticationFilter.
- RateLimitFilter.
- PasswordEncoder.
- JwtService.
- OutboundHttpClientConfig.
- UrlSafetyValidator.
- ValidatedDnsResolver.

The configured outbound HTTP client is made available to the modules that use it.

## Stage 8 — Scheduled Task Initialization

The monitoring scheduler is initialized.

The monitoring engine periodically checks for monitors that are due.

This work happens independently of whether a user opens the dashboard.

## Stage 9 — Embedded Server Startup

Spring Boot starts its embedded web server.

TraceNest uses port:

```text
8080
```

The application can now accept HTTP requests.

## Complete Startup Flow

```text
Java Process Starts
        |
        v
BackendApplication.main()
        |
        v
Spring Application Context
        |
        v
Component Scanning
        |
        v
Configuration Loading
        |
        v
Datasource Initialization
        |
        v
Flyway Migrations
        |
        v
Hibernate Validation
        |
        v
Security and Bean Initialization
        |
        v
Scheduled Task Initialization
        |
        v
Embedded Tomcat Starts
        |
        v
Application Ready
```

---

# 4. Complete Incoming HTTP Request Lifecycle

This is one of the most important flows to understand during an interview.

Whenever a client sends a request to TraceNest, the request passes through several backend layers.

For a protected endpoint, the general flow is:

```text
Client
  |
  v
Embedded Tomcat
  |
  v
Servlet Filter Chain
  |
  v
Rate Limiting Filter
  |
  v
JWT Authentication Filter
  |
  v
Spring Security Authorization
  |
  v
Controller
  |
  v
Service
  |
  v
Repository
  |
  v
PostgreSQL
  |
  v
Service
  |
  v
Controller
  |
  v
JSON Response
```

The exact filters and their execution order are determined by the configured Spring Security filter chain.

## 4.1 Client Sends Request

Example:

```http
GET /api/monitors
Authorization: Bearer <JWT>
```

The request reaches the embedded Tomcat server.

## 4.2 Filter Chain Processing

The configured filters execute before the controller.

The rate limiter handles the protected login and registration paths according to its configured rules.

The JWT authentication filter extracts the bearer token from protected requests.

## 4.3 JWT Validation

The authentication filter delegates token validation to the JWT service.

Validation includes the token's signature and expiry, along with the configured user/account checks.

If authentication succeeds, the authenticated principal is placed in Spring Security's security context.

If authentication fails, the request is rejected.

## 4.4 Authorization

Spring Security determines whether the endpoint requires authentication.

Public endpoints include the configured authentication routes, webhook receiver routes and API documentation routes.

Other protected endpoints require an authenticated user.

## 4.5 Controller Layer

The request reaches the appropriate REST controller.

The controller is responsible for:

- Mapping HTTP routes.
- Receiving request DTOs.
- Triggering validation.
- Calling the service layer.
- Returning response DTOs.

Controllers should not contain complex business logic.

## 4.6 Service Layer

The service contains the business logic.

Examples:

- Creating a monitor.
- Executing an API request.
- Opening an incident.
- Replaying a webhook.
- Generating analytics.

The service coordinates repositories and other services.

## 4.7 Repository Layer

Repositories handle persistence.

They use Spring Data JPA and custom queries where necessary.

Owner-scoped repository methods ensure that private resources are retrieved using the authenticated user's identity.

## 4.8 Response Generation

The controller returns a DTO.

Spring serializes the response into JSON.

The embedded server sends the response back to the client.

---

# 5. Complete Authentication Flow

TraceNest uses JWT authentication.

The registration flow:

```text
Client
  |
  v
POST /api/auth/register
  |
  v
AuthController
  |
  v
AuthService
  |
  v
Validate Registration
  |
  v
Check Existing Email
  |
  v
BCrypt Password Hashing
  |
  v
UserAccountRepository
  |
  v
PostgreSQL
  |
  v
Registration Response
```

The login flow:

```text
Client
  |
  v
POST /api/auth/login
  |
  v
AuthController
  |
  v
AuthService
  |
  v
Find User
  |
  v
Verify BCrypt Password
  |
  v
Generate JWT
  |
  v
Return Token
```

For subsequent protected requests:

```text
Client
  |
  v
Authorization: Bearer JWT
  |
  v
JwtAuthenticationFilter
  |
  v
JwtService
  |
  v
Validate Signature and Expiry
  |
  v
Verify User Account
  |
  v
Set Authentication Context
  |
  v
Controller
```

Important security principle:

The backend derives the authenticated user identity from the security context. It does not trust a user ID supplied by the client to decide resource ownership.

---

# 6. Complete Database Interaction Flow

TraceNest follows a layered persistence approach.

```text
REST Controller
      |
      v
Service Layer
      |
      v
Repository Interface
      |
      v
Spring Data JPA
      |
      v
Hibernate
      |
      v
JDBC
      |
      v
HikariCP
      |
      v
PostgreSQL
```

## 6.1 Controller

Accepts and validates the incoming request.

## 6.2 Service

Applies business rules and determines which database operations are required.

## 6.3 Repository

Executes the required query through Spring Data JPA.

## 6.4 Hibernate

Maps Java entities to relational database structures.

## 6.5 HikariCP

Manages database connections through a connection pool.

## 6.6 PostgreSQL

Executes SQL operations and stores the data.

The result is mapped back through the persistence layer to the service and controller.

---

# 7. Complete API Monitoring Flow

Monitoring is a background operation.

It does not depend on a client request.

The scheduler periodically invokes the monitoring engine.

```text
Spring Scheduler
       |
       v
MonitoringEngineService
       |
       v
Find Due Monitors
       |
       v
Validate Monitor URL
       |
       v
Outbound HTTP Client
       |
       v
Target API
       |
       v
Receive HTTP Response
       |
       v
Calculate Response Time
       |
       v
Determine UP / DOWN
       |
       v
Save MonitoringResult
       |
       v
IncidentService
       |
       +---- DOWN ----> Create / Update Incident
       |                       |
       |                       v
       |                Create Notification
       |
       +---- UP ------> Resolve Active Incident
                               |
                               v
                        Create Notification
```

The monitoring engine:

1. Finds monitors whose next check is due.
2. Validates their target URLs.
3. Executes outbound HTTP requests.
4. Measures response time.
5. Evaluates the result.
6. Saves monitoring history.
7. Passes the result to incident processing.

The current status evaluation treats 2xx and 3xx responses as UP.

Other HTTP status responses and execution failures are treated as DOWN.

The scheduler uses a fixed delay of 10 seconds to poll for due monitors. Individual monitor intervals determine when each monitor should be checked.

---

# 8. Complete Webhook Flow

Webhook functionality has two main paths:

1. Receiving webhook events.
2. Replaying previously received events.

## 8.1 Webhook Endpoint Creation

```text
Authenticated User
       |
       v
WebhookEndpointController
       |
       v
WebhookEndpointService
       |
       v
Generate Random Token
       |
       v
SHA-256 Token Hash
       |
       v
Save Endpoint and Hash
       |
       v
Return Endpoint Details and Raw Token
```

The raw token is provided to the user when the endpoint is created.

The database stores the token hash.

## 8.2 Receiving an External Webhook

```text
External Provider
       |
       v
POST /api/webhooks/{token}
       |
       v
WebhookReceiverController
       |
       v
Hash Incoming Token
       |
       v
Find Active Endpoint
       |
       v
Capture Request Information
       |
       v
WebhookEventService
       |
       v
Save WebhookEvent
       |
       v
Return Receiver Response
```

The receiver does not require a TraceNest user JWT.

The endpoint token identifies the receiving endpoint.

Management operations remain protected by JWT and owner-scoped access.

## 8.3 Viewing Webhook Events

```text
Authenticated User
       |
       v
WebhookEventController
       |
       v
Verify Endpoint Ownership
       |
       v
WebhookEventService
       |
       v
WebhookEventRepository
       |
       v
Return Event DTO
```

## 8.4 Replaying a Webhook

```text
Authenticated User
       |
       v
Replay Request
       |
       v
WebhookReplayController
       |
       v
WebhookReplayService
       |
       v
Verify Event Ownership
       |
       v
Validate Destination URL
       |
       v
Prepare Original Method and Payload
       |
       v
Apply Validated Custom Headers
       |
       v
Execute Outbound HTTP Request
       |
       v
Capture Response
       |
       v
Save WebhookReplay
       |
       v
Return Replay Result
```

The replay process preserves the original request method and payload, with the replay destination and allowed custom headers supplied by the user.

---

# 9. Complete API Testing Flow

The API testing module allows users to execute HTTP requests manually.

It also supports saved requests, collections and environments.

```text
User
 |
 v
API Testing Client
 |
 v
ApiTestingController
 |
 v
ApiTestingService
 |
 v
Validate HTTP Method
 |
 v
Validate URL
 |
 v
Validate Headers
 |
 v
Validate Request Body
 |
 v
Resolve Environment Variables
 |
 v
Outbound HTTP Client
 |
 v
Target API
 |
 v
Capture Response
 |
 v
Save Execution History
 |
 v
Return Response DTO
```

The module supports:

- GET.
- POST.
- PUT.
- PATCH.
- DELETE.

Important validation and safety controls include:

- Request body size limit of 2 MB.
- Header validation.
- Restricted headers.
- URL safety validation.
- Environment variable resolution.
- Outbound request timeouts.
- Redirects disabled.
- Execution history.

Saved requests and collections are stored separately from individual executions.

This allows users to reuse requests without losing execution history.

---

# 10. Complete Incident and Notification Flow

Incidents are created from monitoring results.

Notifications communicate important incident changes to users.

```text
Monitoring Result
       |
       v
IncidentService
       |
       +-------------------------+
       |                         |
       v                         v
      DOWN                       UP
       |                         |
       v                         v
Find Active Incident       Find Active Incident
       |                         |
       v                         v
Create or Update           Resolve Incident
       |                         |
       v                         v
Create Opened              Create Resolved
Notification               Notification
       |                         |
       +------------+------------+
                    |
                    v
             NotificationService
                    |
                    v
             UserNotification
                    |
                    v
               PostgreSQL
```

The notification APIs allow users to:

- View recent notifications.
- Check unread notification count.
- Mark an individual notification as read.
- Mark all notifications as read.

TraceNest currently uses in-app notifications.

Push notification delivery is not part of the current implementation.

---

# 11. Complete Dashboard and Analytics Flow

The dashboard and analytics modules retrieve aggregated information.

They do not need to load every database entity into memory.

```text
Client
  |
  v
Dashboard / Analytics Controller
  |
  v
DashboardService / AnalyticsService
  |
  v
Repository Queries
  |
  v
PostgreSQL Aggregation
  |
  v
Projection / Aggregate Results
  |
  v
Response DTO
  |
  v
Client Dashboard
```

The backend provides monitoring summaries, historical trends and analytics for configured date ranges.

Supported report ranges include:

- 24 hours.
- 7 days.
- 30 days.

CSV reporting converts the relevant data into a downloadable tabular format.

The implementation fills missing calendar days with zero values in the daily report series so that reports can represent continuous dates.

Webhook analytics are handled separately by the webhook analytics module.

---

# 12. Error Handling and Logging Flow

TraceNest centralizes exception handling using its global exception handler.

The general flow:

```text
Request
  |
  v
Controller / Service
  |
  v
Exception Occurs
  |
  v
GlobalExceptionHandler
  |
  v
Identify Exception Type
  |
  +---- Validation Error ------> 400
  |
  +---- Resource Not Found ----> 404
  |
  +---- Invalid Request -------> 400
  |
  +---- Other Error -----------> 500
  |
  v
Standard Error Response
```

The handler avoids exposing internal exception details to API clients.

Server-side logs contain the diagnostic information required for troubleshooting.

Current logging configuration uses:

```properties
logging.level.root=INFO
logging.level.com.tracenest.backend=INFO
logging.level.org.springframework=WARN
logging.level.org.hibernate=WARN
logging.level.org.flywaydb=INFO
```

The console pattern includes the timestamp, log level, thread and logger name.

Sensitive information such as passwords, JWT secrets and authorization tokens should never be logged.

---

# 13. Application Configuration

The application configuration is environment-driven.

Current configuration:

```properties
spring.application.name=tracenest

# PostgreSQL connection
spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/tracenest}
spring.datasource.username=${DB_USERNAME:tracenest}
spring.datasource.password=${DB_PASSWORD}

# JPA configuration
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.show-sql=false
spring.jpa.open-in-view=false

# Webhook configuration
tracenest.webhook.base-url=${WEBHOOK_BASE_URL:http://localhost:8080/api/webhooks/}

# JWT configuration
tracenest.jwt.secret=${JWT_SECRET}
tracenest.jwt.expiration-ms=${JWT_EXPIRATION_MS:86400000}

# Flyway
spring.flyway.enabled=true
spring.flyway.baseline-on-migrate=false
spring.flyway.baseline-version=1
spring.flyway.baseline-description=Existing TraceNest schema

# Logging
logging.level.root=INFO
logging.level.com.tracenest.backend=INFO
logging.level.org.springframework=WARN
logging.level.org.hibernate=WARN
logging.level.org.flywaydb=INFO
logging.pattern.console=%d{yyyy-MM-dd HH:mm:ss} %-5level [%thread] %logger{36} - %msg%n
```

## 13.1 Environment Variables

The backend expects the following configuration values.

| Variable | Purpose | Example / Default |
|---|---|---|
| DB_URL | PostgreSQL JDBC URL | Localhost URL by default |
| DB_USERNAME | Database username | `tracenest` in local setup |
| DB_PASSWORD | Database password | Supplied through environment |
| JWT_SECRET | JWT signing secret | Supplied securely |
| JWT_EXPIRATION_MS | Token lifetime | `86400000` |
| WEBHOOK_BASE_URL | Public receiver URL prefix | Localhost default |

Never commit actual database passwords or JWT signing secrets to GitHub.

The production webhook base URL must be changed from localhost to the actual reachable backend URL.

---

# 14. Current Local Development Environment

The current development environment uses:

| Component | Current setup |
|---|---|
| Operating System | Windows 11 |
| Java | Java 17 |
| Backend Framework | Spring Boot 4.2.0 |
| Build Tool | Maven Wrapper |
| Database | PostgreSQL 17 |
| Database Connection Pool | HikariCP |
| ORM | Hibernate / Spring Data JPA |
| Migration Tool | Flyway |
| Application Port | 8080 |
| Container Runtime | Docker |
| Docker Version | 29.10.1 |
| Docker Compose | 5.8.1 |

The backend source directory:

```text
C:\TraceNest\backend
```

The documentation directory:

```text
C:\TraceNest\documentation\backend
```

The PostgreSQL container is named:

```text
tracenest-postgres
```

The database is named:

```text
tracenest
```

The application connects to the local PostgreSQL instance using the configured JDBC URL.

---

# 15. Current Database and Flyway Status

Flyway was introduced after the initial database schema had already been created.

The original schema was exported into:

```text
src/main/resources/db/migration/V1__initial_schema.sql
```

The original database was baselined at version 1.

A separate temporary database named:

```text
tracenest_migration_test
```

was used to verify that the V1 SQL migration could create the schema successfully.

The migration test confirmed:

- The migration executed successfully.
- The expected application tables were created.
- Flyway recorded the migration history.
- Hibernate validation succeeded.
- The Maven build completed successfully.

The application uses:

```properties
spring.jpa.hibernate.ddl-auto=validate
```

The existing schema is therefore managed by Flyway rather than Hibernate automatic updates.

The temporary migration test database was created for verification and should not be confused with the main application database.

---

# 16. Local Build and Run Commands

These are the main commands used during local development.

Open PowerShell:

```powershell
cd C:\TraceNest\backend
```

## 16.1 Verify Java

```powershell
java -version
```

Confirm that Java 17 is active.

## 16.2 Check Docker

```powershell
docker --version
docker compose version
```

## 16.3 Start PostgreSQL

If the existing PostgreSQL Compose configuration is in the backend directory:

```powershell
docker compose up -d
```

Check containers:

```powershell
docker compose ps
```

Check the PostgreSQL container:

```powershell
docker logs tracenest-postgres
```

## 16.4 Build the Backend

```powershell
.\mvnw.cmd clean package
```

This:

1. Cleans previous build output.
2. Compiles the source.
3. Runs the configured Maven build lifecycle.
4. Packages the application JAR.

## 16.5 Run the Application

```powershell
.\mvnw.cmd spring-boot:run
```

Alternatively, after a successful package build:

```powershell
java -jar .\target\backend-*.jar
```

The required environment variables must be available to the process.

## 16.6 Verify Application Startup

Check the console output for:

- Database connection initialization.
- Flyway migration status.
- Hibernate validation.
- Embedded Tomcat startup.
- Application started successfully.

The application listens on port 8080.

## 16.7 Stop PostgreSQL

```powershell
docker compose down
```

This stops and removes the containers created by the Compose project.

A named database volume is separate from the container lifecycle. Do not remove volumes unless intentionally resetting the database.

---

# 17. Deployment Readiness Assessment

Before Dockerizing the application, we should distinguish completed backend work from deployment work that remains.

## 17.1 Backend Implementation

| Area | Status |
|---|---|
| Spring Boot application | Implemented |
| Authentication | Implemented |
| JWT validation | Implemented |
| BCrypt password hashing | Implemented |
| Owner-scoped access | Implemented |
| API monitoring | Implemented |
| Monitoring history | Implemented |
| Incident lifecycle | Implemented |
| In-app notifications | Implemented |
| Webhook endpoint management | Implemented |
| Webhook receiver | Implemented |
| Webhook event storage | Implemented |
| Webhook replay | Implemented |
| Webhook analytics | Implemented |
| API testing client | Implemented |
| Saved requests | Implemented |
| Collections | Implemented |
| Environments | Implemented |
| Execution history | Implemented |
| Dashboard | Implemented |
| Analytics and reporting | Implemented |
| CSV exports | Implemented |
| URL safety validation | Implemented |
| Rate limiting | Implemented |
| Global exception handling | Implemented |
| Logging configuration | Implemented |
| OpenAPI documentation | Completed |
| Flyway migrations | Configured and verified |
| Maven package build | Successful |

## 17.2 Deployment Work

| Area | Status |
|---|---|
| Dockerfile for backend | Pending |
| Backend Docker image | Pending |
| Final Docker Compose architecture | Pending |
| Container environment configuration | Pending |
| Container-to-container database networking | Pending |
| Persistent database volume verification | Pending |
| Container startup ordering and readiness | Pending |
| Container health checks | Pending |
| Production secret management | Pending |
| Linux VM setup | Pending |
| Reverse proxy | Pending |
| HTTPS certificate | Pending |
| Domain configuration | Pending |
| Automated deployment | Pending |
| Backup and restore procedure | Pending |
| Production monitoring | Pending |

The backend implementation is substantially complete, but the deployment environment still needs to be built and verified.

---

# 18. Docker Preparation — What We Need to Understand

Dockerization means packaging the Spring Boot application and its runtime dependencies into containers.

The planned architecture is:

```text
                  CLIENT APPLICATION
                          |
                          v
                       INTERNET
                          |
                          v
                    REVERSE PROXY
                     (Future Nginx)
                          |
                          v
                  SPRING BOOT CONTAINER
                          |
                          v
                  POSTGRESQL CONTAINER
                          |
                          v
                    PERSISTENT VOLUME
```

Initially, the backend and PostgreSQL will run through Docker Compose.

The database will use persistent storage so that restarting or replacing its container does not automatically remove application data.

## 18.1 Why Dockerize the Backend?

Docker provides:

- Consistent runtime packaging.
- Reproducible environments.
- Easier local deployment.
- Simplified Linux deployment.
- Isolation between services.
- Easier application versioning.
- A straightforward path to Docker Compose.

Instead of manually installing Java and configuring the backend on every machine, the application can run from a built image.

## 18.2 Why Docker Compose?

TraceNest currently needs at least two runtime services:

1. Spring Boot backend.
2. PostgreSQL database.

Docker Compose defines how these services run together.

It can manage:

- Container definitions.
- Environment variables.
- Networks.
- Persistent volumes.
- Port mappings.
- Startup dependencies.
- Health checks.

## 18.3 Important Networking Difference

When the backend runs directly on Windows, it can connect to PostgreSQL through:

```text
jdbc:postgresql://localhost:5432/tracenest
```

When the backend runs inside a Docker container, `localhost` refers to the backend container itself.

It does not refer to the PostgreSQL container.

The containerized backend must connect through the PostgreSQL service name on the Compose network.

For example, if the database service is named `postgres`:

```text
jdbc:postgresql://postgres:5432/tracenest
```

This distinction is essential for Docker networking.

---

# 19. Planned Docker Project Structure

The planned structure is:

```text
C:\TraceNest\backend
|
+-- src
|   +-- main
|   |   +-- java
|   |   +-- resources
|   |       +-- application.properties
|   |       +-- db
|   |           +-- migration
|   |
+-- target
|   +-- backend-*.jar
|
+-- Dockerfile
|
+-- .dockerignore
|
+-- docker-compose.yml
|
+-- .env.example
|
+-- .gitignore
|
+-- pom.xml
```

The exact Docker configuration will be created and verified during the next implementation phase.

The production `.env` file should not be committed to Git.

The `.env.example` file should contain placeholder values only.

---

# 20. Planned Docker Build Process

The backend image will be built from the packaged Spring Boot JAR.

The conceptual flow:

```text
Java Source Code
       |
       v
Maven Build
       |
       v
Executable JAR
       |
       v
Docker Image Build
       |
       v
TraceNest Backend Image
       |
       v
Docker Container
       |
       v
Application Starts
```

A multi-stage Docker build can be considered.

The build stage compiles the application.

The runtime stage contains only the application artifact and Java runtime required to execute it.

This avoids shipping unnecessary build tools in the runtime image.

The exact Java base image must be compatible with Java 17 and the selected Spring Boot version.

---

# 21. Planned Docker Compose Runtime

The initial Compose environment will contain:

```text
Docker Compose
      |
      +-------------------------+
      |                         |
      v                         v
Backend Service           PostgreSQL Service
      |                         |
      |                         v
      |                    Persistent Volume
      |                         |
      +-----------+-------------+
                  |
                  v
             Docker Network
```

The backend service will:

- Use the TraceNest backend image.
- Receive database configuration through environment variables.
- Receive the JWT secret through secure runtime configuration.
- Connect to PostgreSQL using the Compose service name.
- Expose the application port as required.

The PostgreSQL service will:

- Use a PostgreSQL image.
- Receive database name, username and password through environment configuration.
- Store database files in a named volume.
- Be accessible to the backend over the internal Compose network.

The database port does not need to be publicly exposed on a production server.

---

# 22. Docker Readiness Considerations

Before using Docker Compose in production, the following must be verified.

## 22.1 Startup Ordering

Starting the PostgreSQL container does not guarantee that PostgreSQL is ready to accept connections.

The backend should not assume that the database is ready simply because its container has started.

A database health check and appropriate dependency handling should be configured.

## 22.2 Persistent Storage

The PostgreSQL data directory must use a persistent Docker volume.

Removing and recreating a database container must not accidentally remove the database volume.

## 22.3 Environment Variables

The backend must receive:

- Database URL.
- Database username.
- Database password.
- JWT secret.
- JWT expiration.
- Webhook base URL.

The container configuration must not contain hardcoded production secrets.

## 22.4 Port Exposure

The backend port may be exposed to the host for local testing.

In production, a reverse proxy should normally be the public entry point.

PostgreSQL should remain on the internal Docker network unless there is a specific administrative requirement.

## 22.5 Logs

Container logs should be accessible using Docker commands.

For example:

```powershell
docker compose logs -f backend
```

The service name will depend on the final Compose configuration.

## 22.6 Health Checks

A production deployment should verify application readiness and database availability.

Health checks should distinguish between:

- Container process running.
- Application started.
- Application ready to serve requests.
- Database reachable.

A running container is not necessarily a healthy application.

---

# 23. Deployment Target and Infrastructure Plan

The preferred deployment direction is an Ubuntu VM on Oracle Cloud's Always Free offering, subject to current account eligibility, regional capacity and free-tier availability.

The target approach:

```text
Oracle Cloud Ubuntu VM
          |
          v
        Docker
          |
          v
    Docker Compose
          |
          +--------------------+
          |                    |
          v                    v
   TraceNest Backend       PostgreSQL
          |
          v
   Future Reverse Proxy
          |
          v
       HTTPS
```

The original target discussed was an Ubuntu 24.04 VM with an ARM-based configuration, subject to available free-tier capacity.

The deployment plan must be validated against the actual VM shape and available resources.

Free-tier availability and usage terms can change, and free compute capacity is not guaranteed.

The ₹0 monthly infrastructure target remains a goal, not a guarantee of permanent availability.

Redis is not required by the current backend implementation. It should not be added to the initial deployment unless a concrete requirement emerges.

---

# 24. Production Considerations Before Public Deployment

Dockerizing the application is not the same as making it production-ready.

The following areas need attention before exposing TraceNest publicly.

## 24.1 Secrets

- Use a strong JWT signing secret.
- Keep database credentials outside source control.
- Restrict access to deployment environment files.
- Plan secret rotation.
- Never print secrets in logs.

## 24.2 Database

- Configure persistent storage.
- Test database backups.
- Test restoration from backup.
- Review migration behavior.
- Restrict external database access.
- Monitor database storage growth.

## 24.3 Network Security

- Restrict public inbound ports.
- Use HTTPS through a reverse proxy.
- Keep PostgreSQL private.
- Apply firewall rules.
- Add outbound egress restrictions for SSRF defense.

## 24.4 Application Security

- Review authentication and authorization.
- Review owner-scoped queries.
- Review public webhook receiver protections.
- Review replay URL validation.
- Review rate limiting.
- Avoid sensitive request and response logging.

## 24.5 Reliability

- Configure health checks.
- Review scheduler behavior after restarts.
- Monitor database connection-pool usage.
- Define incident recovery procedures.
- Define backup and restore procedures.

## 24.6 Monitoring

The monitoring application itself needs operational monitoring.

A future setup could include:

- Application health checks.
- CPU and memory metrics.
- Database metrics.
- Container metrics.
- Centralized logs.
- Prometheus.
- Grafana.

These are future operational improvements, not prerequisites for documenting the existing backend.

---

# 25. Important Limitations to Remember During Deployment

The current backend has several single-instance assumptions.

They should be understood before scaling to multiple replicas.

1. The in-memory rate limiter is local to one application instance.
2. Spring scheduling does not automatically provide distributed coordination.
3. Active incident creation is not protected by a database-level uniqueness guarantee.
4. Webhook replay currently uses a separate Java HTTP client configuration.
5. Application-level SSRF validation should be complemented by network-level egress controls.
6. Timestamp handling needs a consistent timezone convention.
7. Some database ownership columns and entity nullability rules need schema alignment.
8. Webhook event payload retention and size policies need production review.

These do not prevent local Dockerization.

They are important considerations for a public production deployment and future horizontal scaling.

---

# 26. Final Pre-Docker Checklist

Before starting Docker implementation, verify the following.

## Backend

- [ ] Application starts successfully.
- [ ] Maven package build succeeds.
- [ ] Java 17 is active.
- [ ] All modules have been implemented.
- [ ] API documentation is complete.
- [ ] Technical documentation is complete.
- [ ] No unresolved compilation errors remain.

## Database

- [ ] PostgreSQL starts successfully.
- [ ] Application connects to PostgreSQL.
- [ ] Flyway migration history is valid.
- [ ] Hibernate validation succeeds.
- [ ] Database backup exists.
- [ ] Persistent volume behavior is understood.

## Configuration

- [ ] No production secrets are committed.
- [ ] JWT secret comes from the environment.
- [ ] Database password comes from the environment.
- [ ] Webhook base URL can be changed for deployment.
- [ ] Local and deployment configurations are separated appropriately.

## Docker

- [ ] Docker Desktop is running.
- [ ] Docker version is verified.
- [ ] Docker Compose version is verified.
- [ ] Dockerfile is ready to be created.
- [ ] Compose configuration is ready to be created.
- [ ] Container networking is understood.
- [ ] Database persistence is planned.

---

# 27. Final Backend Architecture Explanation for Interviews

A complete explanation of TraceNest:

"TraceNest is an API monitoring, webhook debugging and testing platform built using Java 17 and Spring Boot.

I designed the backend as a modular monolith. Its modules include authentication, API monitoring, webhook inspection and replay, API testing, saved requests, collections, environments, incident management, notifications and analytics.

PostgreSQL is used for relational persistence, Spring Data JPA handles entity persistence, and Flyway manages versioned database migrations. Hibernate is configured to validate the schema rather than automatically modify it.

Authentication is JWT-based, with BCrypt password hashing. Authorization is enforced through owner-scoped repository queries so that users can access only their own resources.

The monitoring engine runs scheduled checks against configured APIs. It records monitoring history and updates incident state based on the results. Incident changes generate in-app notifications.

Webhook receivers accept external events using endpoint-specific tokens. Events are stored for inspection and can be replayed to validated destinations.

The API testing module supports manual HTTP requests, saved requests, collections, environments and execution history.

For outbound HTTP requests, the monitoring and API testing modules use a shared Apache HttpClient configuration with connection pooling, timeouts, disabled redirects and URL safety validation.

The backend also provides dashboard analytics, date-based reporting and CSV exports.

I chose a modular monolith because it keeps development and deployment manageable while maintaining clear separation of responsibilities. The next infrastructure step is Dockerizing the backend and PostgreSQL using Docker Compose, followed by deployment to a Linux VM."

---

# 28. Final Project Status

At the end of the backend implementation and documentation phase:

**Backend implementation:** Completed.

**API documentation:** Completed.

**Technical module documentation:** Completed.

**Architecture and trade-off documentation:** Completed.

**Complete execution-flow documentation:** Completed.

**Dockerization:** Next implementation phase.

**Linux deployment:** Planned after Docker verification.

**Public production deployment:** Not yet completed.

The next stage is no longer about adding another backend module.

It is about packaging the existing backend reliably, verifying container-to-container communication, preserving database data, and preparing the application for deployment.

---

**End of Document 12 — Complete Backend Execution Flow, Deployment Readiness and Docker Preparation**
