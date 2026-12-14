# TraceNest Backend — Architecture and Package Structure

> Source baseline: uploaded `backend.zip`  
> Project coordinates: `com.tracenest:backend:0.0.1-SNAPSHOT`  
> Java: 17  
> Spring Boot parent: 4.2.0

## 1. Purpose of this document

This document explains the architecture visible in the current TraceNest backend source. It is intentionally focused on the implementation that exists in the uploaded source, rather than an idealized or proposed architecture.

The backend provides REST APIs for API monitoring, webhook inspection and replay, API request execution, environments, incidents, notifications, analytics, authentication, and health checks.

## 2. High-level architecture

TraceNest currently uses a **layered modular-monolith architecture**.

- **Monolith:** the backend is packaged and started as one Spring Boot application.
- **Modular:** related responsibilities are separated into packages and feature-specific classes.
- **Layered:** HTTP controllers, business services, persistence repositories, and database entities have distinct responsibilities.

The source does not show independently deployable microservices. The application is started through one `BackendApplication` class.

### Logical request path

```text
HTTP client (mobile app / Swagger / other client)
                 |
                 v
        Spring MVC request mapping
                 |
                 v
       Spring Security filter chain
        |                    |
        |                    +--> RateLimitFilter
        +--> JwtAuthenticationFilter
                 |
                 v
             Controller
                 |
                 v
              Service
        (business rules / orchestration)
                 |
                 v
             Repository
                 |
                 v
             PostgreSQL
```

This is a logical overview. Exact filter invocation and exception behavior are governed by the Spring Security configuration and filter implementations.

### Outbound HTTP path

The backend also makes outbound HTTP requests for monitoring checks, API test execution, and webhook replay. The source includes a shared Apache HttpClient 5 configuration and a custom DNS resolver/URL validator.

```text
Feature service
     |
     v
UrlSafetyValidator (where called)
     |
     v
Shared Apache CloseableHttpClient
     |
     v
ValidatedDnsResolver
     |
     v
Remote HTTP endpoint
```

The exact outbound path varies by service. Do not assume every outbound HTTP call follows an identical path without checking that service's implementation.

## 3. Application bootstrap

**File:** `BackendApplication.java`

The class contains:

- `@SpringBootApplication`: enables Spring Boot application configuration and component scanning from the `com.tracenest.backend` package.
- `@EnableScheduling`: enables Spring's scheduled-task infrastructure.
- `SpringApplication.run(...)`: starts the application context and embedded web application.

The scheduling annotation is important because the monitoring engine contains scheduled monitoring logic. Scheduling is enabled at the application level rather than inside an individual controller.

## 4. Package responsibilities

The root package is:

```text
com.tracenest.backend
```

### 4.1 `config`

Contains Spring configuration classes that assemble application infrastructure.

| Class | Responsibility visible in source |
|---|---|
| `SecurityConfig` | Configures stateless Spring Security, public route matchers, authenticated routes, JWT filter placement, rate-limit filter placement, and BCrypt password encoding. |
| `OutboundHttpClientConfig` | Creates the shared Apache HttpClient 5 client and connection manager with timeout, pooling, connection lifetime, idle/expired connection eviction, and redirect/retry settings. |
| `OpenApiConfig` | Defines TraceNest OpenAPI metadata, the HTTP Bearer JWT scheme, and a customizer that adds security requirements to documented operations except the configured public auth and webhook receiver operations. |

**Why keep these in `config`?** These classes assemble framework-level components and policies. They are not feature-specific business workflows.

### 4.2 `controller`

Contains REST controllers. Their job is to expose HTTP routes, bind request parameters/bodies, call services, and return HTTP responses.

Controllers in the current source:

- Authentication: `AuthController`
- Health: `HealthController`
- API monitors: `ApiMonitorController`, `MonitoringEngineController`, `MonitoringResultController`, `MonitoringStatisticsController`
- API testing and request organization: `ApiTestingController`, `ApiSavedRequestController`, `ApiRequestCollectionController`, `ApiRequestExecutionController`, `ApiEnvironmentController`
- Incidents and notifications: `IncidentController`, `NotificationController`
- Webhooks: `WebhookEndpointController`, `WebhookReceiverController`, `WebhookEventController`, `WebhookReplayController`
- Analytics and dashboard: `DashboardController`, `MonitoringAnalyticsController`, `IncidentAnalyticsController`, `WebhookAnalyticsController`, `WebhookTrendAnalyticsController`, `ConsolidatedAnalyticsController`, `AnalyticsExportController`

There are multiple controllers for the monitoring and webhook domains because separate API concerns (management, execution/receiving, history, statistics, analytics) are exposed through different route groups.

### 4.3 `dto`

Contains request and response data-transfer objects.

Examples include:

- Authentication: `UserRegistrationRequest`, `UserLoginRequest`, `AuthResponse`
- Monitoring: `ApiMonitorRequest`, `MonitoringResultResponse`, `MonitorStatisticsResponse`
- API testing: `ApiTestRequest`, `ApiTestResponse`
- Saved requests and collections: `ApiSavedRequestRequest`, `ApiSavedRequestResponse`, `ApiRequestCollectionRequest`, `ApiRequestCollectionResponse`
- Environments: `ApiEnvironmentRequest`, `ApiEnvironmentResponse`
- Webhooks: endpoint, event, replay, and analytics request/response classes
- Incidents and notifications: `IncidentResponse`, `NotificationResponse`, `UnreadNotificationResponse`
- Analytics: daily-statistics and consolidated response classes

**Why DTOs instead of returning every entity directly?** DTOs define the external API contract separately from the persistence model. They can expose only selected fields and avoid making the database entity structure the API contract. The source uses DTOs in many response paths, although some controller methods also return entities directly; this is a mixed implementation and should be described honestly.

### 4.4 `entity`

Contains JPA persistence models mapped to database tables.

The uploaded source contains these entity classes:

1. `UserAccount`
2. `ApiMonitor`
3. `MonitoringResult`
4. `Incident`
5. `UserNotification`
6. `WebhookEndpoint`
7. `WebhookEvent`
8. `WebhookReplay`
9. `ApiSavedRequest`
10. `ApiRequestCollection`
11. `ApiRequestExecution`
12. `ApiEnvironment`

Entities represent persisted application state. They are not the same thing as request/response DTOs.

### 4.5 `repository`

Contains Spring Data JPA repositories. They provide persistence operations and, where needed, custom JPQL/native SQL queries.

Repositories in the source:

- `UserAccountRepository`
- `ApiMonitorRepository`
- `MonitoringResultRepository`
- `IncidentRepository`
- `UserNotificationRepository`
- `WebhookEndpointRepository`
- `WebhookEventRepository`
- `WebhookReplayRepository`
- `ApiSavedRequestRepository`
- `ApiRequestCollectionRepository`
- `ApiRequestExecutionRepository`
- `ApiEnvironmentRepository`

Most extend `JpaRepository` with UUID identifiers. Some contain custom queries for aggregation or specialized retrieval.

**Why repositories?** They keep database access separate from business orchestration. Services can express application behavior without embedding all persistence operations in controllers.

### 4.6 `service`

Contains business logic and orchestration. This is the main application/use-case layer.

Current service classes:

- Identity and authentication: `UserAccountService`, `AuthService`, `JwtService`
- Monitoring: `ApiMonitorService`, `MonitoringEngineService`, `MonitoringStatisticsService`, `MonitoringAnalyticsService`
- API client: `ApiTestingService`, `ApiSavedRequestService`, `ApiRequestCollectionService`, `ApiRequestExecutionService`, `ApiEnvironmentService`, `EnvironmentVariableResolver`
- Incidents and notifications: `IncidentService`, `IncidentAnalyticsService`, `NotificationService`
- Webhooks: `WebhookEndpointService`, `WebhookEventService`, `WebhookReplayService`, `WebhookAnalyticsService`, `WebhookTrendAnalyticsService`
- Dashboard and reporting: `DashboardService`, `ConsolidatedAnalyticsService`, `AnalyticsExportService`

A service may coordinate multiple repositories and other services. For example, monitoring results, incident state, and notifications are connected through the monitoring/incident workflow; the precise behavior is documented in the module-specific chapters.

### 4.7 `security`

Contains security filters and outbound URL/DNS validation helpers.

| Class | Responsibility |
|---|---|
| `JwtAuthenticationFilter` | Processes bearer JWT authentication in the request filter chain. |
| `RateLimitFilter` | Applies the configured request rate-limiting behavior. |
| `UrlSafetyValidator` | Validates outbound target URLs and resolves/checks public IP addresses. |
| `ValidatedDnsResolver` | Supplies DNS resolution to Apache HttpClient through the URL safety validation logic. |

These classes address different threat surfaces: inbound API authentication/abuse and outbound request destination safety.

### 4.8 `exception`

Contains application-specific exceptions and centralized REST exception handling.

- `ResourceNotFoundException`
- `InvalidMonitorUrlException`
- `GlobalExceptionHandler`

`GlobalExceptionHandler` uses `@RestControllerAdvice` to translate selected exceptions into HTTP error responses. It also has a generic unexpected-exception handler that logs the exception and returns a generic 500 response.

### 4.9 `projection`

Contains interfaces used as read-only result shapes for selected database queries and aggregations.

- `MonitoringStatsProjection`
- `DailyMonitoringStatsProjection`
- `DailyIncidentStatsProjection`
- `WebhookHourlyStatsProjection`

A projection can retrieve only the columns/aggregate values needed by a reporting query rather than loading a complete entity. The specific query-to-projection mapping will be explained in the analytics chapter.

### 4.10 `utils`

Contains shared utility logic.

- `AnalyticsDateUtils` centralizes date/range-related helper behavior used by analytics/reporting code.

Utility classes should remain focused on reusable logic rather than becoming a second location for business workflows.

## 5. Technology choices visible in the project

| Technology/library | Use in this backend |
|---|---|
| Java 17 | Application language and runtime target (`java.version` in Maven). |
| Spring Boot 4.2.0 | Application framework and auto-configuration. |
| Spring Web MVC | REST controllers and HTTP request handling. |
| Spring Security | Stateless security filter chain and route authorization. |
| Spring Data JPA | Repository abstraction and ORM integration. |
| Hibernate/JPA | Entity persistence and ORM mapping. |
| PostgreSQL | Relational database driver and configured datasource. |
| Flyway | Versioned database migration management. |
| JJWT 0.12.6 | JWT API/implementation/Jackson integration dependencies. |
| Apache HttpClient 5 | Shared outbound HTTP client, pooling and timeout configuration. |
| Springdoc OpenAPI 3.2.1 | OpenAPI generation and Swagger UI integration. |
| Jakarta Bean Validation | Request validation support. |
| Spring Boot Test | Test framework dependency; uploaded test source includes the application context test. |

The dependency list is in `pom.xml`. This table records the libraries declared by the project; it does not imply every library is used by every module.

## 6. Configuration and environment variables

The uploaded `application.properties` configures:

| Property | Purpose |
|---|---|
| `DB_URL` | Database JDBC URL; defaults to local `tracenest` PostgreSQL database. |
| `DB_USERNAME` | Database username; defaults to `tracenest`. |
| `DB_PASSWORD` | Database password; no literal fallback is configured. |
| `WEBHOOK_BASE_URL` | Base URL used when constructing webhook receiver URLs; defaults to localhost. |
| `JWT_SECRET` | JWT signing secret; supplied externally with no literal fallback. |
| `JWT_EXPIRATION_MS` | JWT expiry duration; defaults to 86,400,000 ms (24 hours). |

JPA is configured with:

- `spring.jpa.hibernate.ddl-auto=validate`: Hibernate validates the mapped schema rather than creating/updating it.
- `spring.jpa.show-sql=false`: SQL statements are not printed through this setting.
- `spring.jpa.open-in-view=false`: Open EntityManager in View is disabled.

Flyway is enabled, with baseline-on-migrate disabled. Logging is configured at INFO for the application and Flyway, WARN for Spring and Hibernate, with a console pattern.

## 7. Database schema and entity overview

The source contains 12 JPA entity classes. Their broad relationships, as indicated by the entity mappings, are:

- A user owns API monitors, saved requests, collections, environments, and webhook endpoints.
- A monitor has monitoring results and incidents.
- An incident can be referenced by user notifications.
- A webhook endpoint has received webhook events.
- A webhook event can have replay records.
- A saved request belongs to a user and may belong to a collection; request executions reference a saved request.

The exact nullable/required constraints, column definitions, indexes, uniqueness rules, and migration behavior must be documented from the entity annotations and `V1__initial_schema.sql` in the dedicated database chapter.

## 8. Request security and public route boundaries

The current `SecurityConfig` configures stateless sessions and declares these route categories public:

- `POST /api/auth/register`
- `POST /api/auth/login`
- `POST /api/webhooks/*`
- `PUT /api/webhooks/*`
- `PATCH /api/webhooks/*`

All other matched requests require authentication.

Swagger/OpenAPI paths are also permitted so the interactive documentation can load:

- `/swagger-ui/**`
- `/swagger-ui.html`
- `/v3/api-docs/**`
- `/v3/api-docs`

The configuration adds `RateLimitFilter` and `JwtAuthenticationFilter` before `UsernamePasswordAuthenticationFilter`, and disables automatic servlet registration of the rate-limit filter to avoid duplicate registration.

The OpenAPI customizer marks documented operations with the Bearer security requirement except the configured public authentication routes and public webhook receiver methods. This is documentation metadata; the actual enforcement remains in Spring Security.

## 9. Scheduled processing

`BackendApplication` has `@EnableScheduling`. This enables scheduled methods in the application. The monitoring module contains scheduled checking logic; its scheduling cadence, due-check algorithm, result persistence, and incident transitions belong in the API Monitoring chapter.

## 10. Why a modular monolith at this stage?

The current implementation is one Spring Boot application with feature responsibilities separated into packages and services. This gives the project:

- One application to build, run, configure, and debug.
- Direct method calls between related backend services.
- A single relational database and transaction boundary.
- Clear feature separation without introducing service-to-service networking and distributed deployment complexity.

The trade-off is that the application is deployed and scaled as one unit. A modular monolith can later be split if independent scaling, team ownership, or operational requirements justify that complexity. The current source does not demonstrate microservice deployment.

## 11. Current architecture boundaries and observations

These are observations from the uploaded source, not necessarily defects:

1. **Mixed response style:** the DTO package is extensive, but some controllers return JPA entities directly. The API contract is therefore not uniformly DTO-based.
2. **Feature separation is package/service based:** modules share one Spring application and database rather than communicating over service APIs.
3. **Outbound HTTP is centralized in configuration:** Apache HttpClient is provided as a shared bean, while individual services decide when/how to use it.
4. **Database schema is migration-led:** Flyway is enabled and Hibernate is configured to validate, so schema changes should be represented by migration scripts.
5. **Scheduled monitoring runs inside the application:** there is no separate scheduler service shown in this source.
6. **Rate limiting is implemented as an application filter:** deployment-level behavior (multiple replicas, reverse proxy address handling, distributed counters) must be assessed separately before production scaling.
7. **SSRF defenses are application-level:** network egress restrictions are not configured by the Java source in this archive and should be considered in deployment hardening.

## 12. Interview-ready architecture explanation

> TraceNest is currently designed as a Spring Boot modular monolith with a layered architecture. Controllers expose REST endpoints, services contain business logic and orchestrate workflows, repositories handle persistence through Spring Data JPA, and entities map to PostgreSQL tables. Cross-cutting concerns such as JWT authentication, rate limiting, outbound URL validation, exception handling, and HTTP client configuration are separated into dedicated security, exception, and configuration packages. We chose this structure to keep the backend understandable and maintainable while avoiding the operational complexity of microservices at the current stage. The application also uses Flyway for versioned schema migrations and Spring scheduling for API monitoring tasks.

## 13. Source files covered

This chapter was prepared from the uploaded backend source, including:

- `pom.xml`
- `BackendApplication.java`
- `application.properties`
- all Java files under `config`, `controller`, `dto`, `entity`, `exception`, `projection`, `repository`, `security`, `service`, and `utils`
- `db/migration/V1__initial_schema.sql`

This chapter is the architecture overview. Detailed module logic, method-level walkthroughs, query explanations, and trade-offs will be covered in separate documents rather than compressed into this overview.
