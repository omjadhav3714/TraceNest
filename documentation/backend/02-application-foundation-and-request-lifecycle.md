# TraceNest Backend — Application Foundation, Configuration and Request Lifecycle

> Source baseline: uploaded `backend.zip`  
> Main class: `com.tracenest.backend.BackendApplication`  
> Java target: 17  
> Spring Boot parent: 4.2.0

## 1. Why this chapter matters

Before understanding individual business modules, it is important to understand how the backend is assembled and how a request travels through it.

This chapter covers:

- the application entry point;
- Spring Boot startup and component scanning;
- dependency injection and bean creation;
- configuration through `application.properties` and environment variables;
- database initialization and schema validation;
- scheduling;
- the inbound HTTP request lifecycle;
- the outbound HTTP client;
- exception translation;
- OpenAPI configuration.

The explanations below are based on the uploaded source. Framework lifecycle details are explained as Spring behavior; they are distinguished from code explicitly written in TraceNest.

## 2. Application entry point

**File:** `src/main/java/com/tracenest/backend/BackendApplication.java`

```java
package com.tracenest.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(BackendApplication.class, args);
    }
}
```

### 2.1 `main()` method

This is the standard Java entry point. The JVM starts execution here.

`SpringApplication.run(BackendApplication.class, args)` starts the Spring Boot application. It creates and refreshes the Spring application context, applies auto-configuration, discovers application components, creates required beans, and starts the embedded web server when the web application context is ready.

The method does not manually instantiate controllers, services, repositories, or configuration classes. Spring manages those objects.

### 2.2 `@SpringBootApplication`

This is a composed Spring Boot annotation. It combines three important behaviors:

1. **`@SpringBootConfiguration`** — identifies this class as a source of Spring configuration.
2. **`@EnableAutoConfiguration`** — asks Spring Boot to configure infrastructure based on the classpath and configuration.
3. **`@ComponentScan`** — scans for Spring-managed components from the package of this class downward.

Because `BackendApplication` is in `com.tracenest.backend`, the default component scan covers subpackages such as:

- `config`
- `controller`
- `service`
- `repository`
- `security`
- `exception`

This is why the application packages are nested below `com.tracenest.backend`.

**Why place the main class at the root package?** It gives component scanning a common root and allows Spring to discover the application components without requiring a separate scan declaration for every package.

### 2.3 `@EnableScheduling`

This enables Spring's scheduled-task processing. It allows scheduled methods (for example, methods annotated with `@Scheduled`) to be discovered and executed by Spring's scheduling infrastructure.

TraceNest uses scheduled monitoring logic in `MonitoringEngineService`. The application-level annotation enables scheduling for the application; the actual monitoring algorithm and timing are explained in the API Monitoring chapter.

It does not itself define the schedule interval. That is determined by the scheduled method's annotation/configuration.

## 3. Spring application context and dependency injection

Spring creates and manages objects called **beans** inside the application context.

In TraceNest, classes such as controllers, services, repositories, security helpers, and configuration classes are managed by Spring through annotations such as:

- `@RestController`
- `@Service`
- `@Repository` (including Spring Data repository interfaces)
- `@Component`
- `@Configuration`

### 3.1 What dependency injection means

A service should not need to manually create its repository with `new`. Instead, it declares the dependency and Spring supplies the managed bean.

Typical pattern used in the project:

```java
@Service
public class SomeService {

    private final SomeRepository repository;

    public SomeService(SomeRepository repository) {
        this.repository = repository;
    }
}
```

This is constructor injection.

### 3.2 Why constructor injection?

Constructor injection makes required dependencies explicit. It also:

- allows fields to be `final`;
- makes an object harder to construct in an incomplete state;
- makes unit testing easier because dependencies can be supplied directly;
- avoids field injection's hidden dependencies.

The example above illustrates the pattern. Each actual service should be examined in its module chapter for its exact dependencies and methods.

### 3.3 Configuration classes and `@Bean`

A configuration class uses `@Configuration` to declare infrastructure setup. A method annotated with `@Bean` creates an object managed by Spring.

TraceNest has three configuration classes:

| Configuration class | Main responsibility |
|---|---|
| `SecurityConfig` | Creates the security filter chain, password encoder, and rate-limit servlet-registration configuration. |
| `OutboundHttpClientConfig` | Creates the shared Apache `CloseableHttpClient`. |
| `OpenApiConfig` | Creates an OpenAPI customizer and declares OpenAPI metadata/security annotations. |

This separates framework assembly from feature business logic.

## 4. Startup lifecycle — conceptual sequence

The following is a simplified view of what happens when the backend starts:

```text
JVM invokes BackendApplication.main()
                 |
                 v
SpringApplication.run(...)
                 |
                 v
Create Spring application context
                 |
                 v
Read application configuration
                 |
                 v
Component scanning and auto-configuration
                 |
                 v
Create/configure Spring beans
                 |
                 +--> Controllers and services
                 +--> Repositories and JPA infrastructure
                 +--> Security filter chain
                 +--> Outbound HTTP client
                 +--> OpenAPI customizer
                 |
                 v
Initialize database infrastructure
                 |
                 +--> Flyway migration validation/application
                 +--> Hibernate entity/schema validation
                 |
                 v
Start embedded web server
                 |
                 v
Application ready to receive requests
```

This diagram is conceptual, not a guarantee of every internal bean-creation ordering detail. Spring Boot coordinates initialization through application-context lifecycle and auto-configuration.

### Database startup note

The project has Flyway enabled and Hibernate configured with `ddl-auto=validate`. In a normal startup, Flyway manages versioned schema changes and Hibernate validates that the mapped schema is compatible. Hibernate is not configured to update the schema automatically.

If the migration fails or the schema does not validate, application startup can fail rather than silently modifying the schema.

## 5. Configuration management

**File:** `src/main/resources/application.properties`

The current source contains:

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

# Flyway database migrations
spring.flyway.enabled=true
spring.flyway.baseline-on-migrate=false
spring.flyway.baseline-version=1
spring.flyway.baseline-description=Existing TraceNest schema

# Logging configuration
logging.level.root=INFO
logging.level.com.tracenest.backend=INFO
logging.level.org.springframework=WARN
logging.level.org.hibernate=WARN
logging.level.org.flywaydb=INFO
logging.pattern.console=%d{yyyy-MM-dd HH:mm:ss} %-5level [%thread] %logger{36} - %msg%n
```

### 5.1 Environment variable placeholder syntax

Spring property placeholders use this form:

```properties
property.name=${ENVIRONMENT_VARIABLE:default-value}
```

For example:

```properties
spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/tracenest}
```

Meaning:

- if `DB_URL` is supplied, Spring uses that value;
- if it is not supplied, Spring uses the local JDBC URL after the colon.

For:

```properties
spring.datasource.password=${DB_PASSWORD}
```

there is no default after the colon. A password must be supplied through the environment or another property source. The application should not depend on a hardcoded database password.

Similarly, `JWT_SECRET` has no default. This avoids silently starting with a predictable literal signing secret.

### 5.2 Current configuration reference

| Property | Environment variable | Default in source | Purpose |
|---|---|---|---|
| `spring.application.name` | — | `tracenest` | Application name. |
| `spring.datasource.url` | `DB_URL` | `jdbc:postgresql://localhost:5432/tracenest` | PostgreSQL JDBC URL. |
| `spring.datasource.username` | `DB_USERNAME` | `tracenest` | Database login. |
| `spring.datasource.password` | `DB_PASSWORD` | No default | Database password. |
| `tracenest.webhook.base-url` | `WEBHOOK_BASE_URL` | `http://localhost:8080/api/webhooks/` | Base URL for generated webhook receiver URLs. |
| `tracenest.jwt.secret` | `JWT_SECRET` | No default | JWT signing secret. |
| `tracenest.jwt.expiration-ms` | `JWT_EXPIRATION_MS` | `86400000` | Token expiry duration in milliseconds (24 hours). |

### 5.3 Why environment-based secrets?

Putting credentials directly into source-controlled properties creates a risk that credentials are committed, copied, or exposed with the repository.

Environment-based configuration allows the same application artifact to run with different settings in local, test, and production environments. The deployment environment supplies its own database and JWT configuration.

Environment variables are not automatically a complete secrets-management solution. Production deployment should still protect access to the environment, avoid printing secrets, and use an appropriate secret store where available.

## 6. JPA and database behavior

The current JPA properties are:

```properties
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.show-sql=false
spring.jpa.open-in-view=false
```

### 6.1 `ddl-auto=validate`

Hibernate checks whether the database schema is compatible with the entity mappings. It does not create or update tables.

**Why this instead of `update`?**

Automatic schema updates can make database changes implicit and difficult to review. TraceNest uses Flyway migration scripts to make schema changes explicit and version-controlled. Hibernate validation then checks the resulting schema against the JPA mappings.

### 6.2 `show-sql=false`

This prevents Hibernate's SQL display setting from printing SQL statements. It keeps routine console output quieter and reduces the risk of exposing query details in ordinary logs.

It does not mean the application performs no SQL logging under every possible logging configuration; it disables this specific Hibernate setting.

### 6.3 `open-in-view=false`

This disables Open EntityManager in View. Persistence access should be completed within the service/transaction boundary rather than relying on a persistence context remaining open while the web response is rendered.

This encourages services to fetch the data they need and return suitable response objects, instead of allowing controller/serialization code to trigger unexpected lazy database access.

## 7. Flyway configuration

The current properties are:

```properties
spring.flyway.enabled=true
spring.flyway.baseline-on-migrate=false
spring.flyway.baseline-version=1
spring.flyway.baseline-description=Existing TraceNest schema
```

Flyway is enabled to apply versioned database migrations.

The project includes the migration file:

```text
src/main/resources/db/migration/V1__initial_schema.sql
```

Flyway uses versioned migration filenames such as `V1__initial_schema.sql` to determine migration order and records migration state in its schema history table.

`baseline-on-migrate=false` means Flyway is not instructed to automatically baseline a non-empty schema during migration. This is important because baselining an existing database is a deliberate adoption step, not something that should silently happen on every startup.

`baseline-version` and `baseline-description` define baseline metadata if a baseline operation is explicitly used. With automatic baselining disabled, these values do not by themselves create a baseline record.

The exact migration contents and schema evolution strategy are covered in the database/Flyway document.

## 8. Scheduling infrastructure

The application enables scheduling through:

```java
@EnableScheduling
```

The monitoring engine contains scheduled logic. Spring's scheduling infrastructure detects scheduled methods in managed beans and invokes them according to their schedule.

A scheduled monitoring workflow is not triggered by an HTTP request from a user. It is initiated by the scheduler, then uses service/repository logic to determine which monitors are due and perform checks.

The detailed flow—including due-time calculation, outbound check execution, persistence, and incident processing—belongs in the API Monitoring module chapter.

## 9. Inbound HTTP request lifecycle

A typical request to a protected TraceNest endpoint travels through these logical stages:

```text
Client sends HTTP request
          |
          v
Embedded servlet container
          |
          v
Spring Security filter chain
          |
          +--> RateLimitFilter
          |
          +--> JwtAuthenticationFilter
          |
          v
Authorization rules
          |
          v
Spring MVC route/controller
          |
          v
Service business logic
          |
          v
Repository / JPA
          |
          v
PostgreSQL
          |
          v
Service returns result
          |
          v
Controller creates HTTP response
          |
          v
Client receives response
```

The exact ordering of filters is configured by `SecurityConfig`; Spring Security's own internal filters also participate. The diagram focuses on TraceNest's two custom filters and the controller/service/persistence layers.

### 9.1 Security filter chain

`SecurityConfig` declares a `SecurityFilterChain` bean.

It configures:

- CSRF disabled;
- stateless session creation;
- a custom authentication entry point that sends HTTP 401 for unauthenticated requests;
- public route matchers;
- authentication for all other requests;
- the rate-limit and JWT filters before `UsernamePasswordAuthenticationFilter`.

The route rules in the uploaded source are:

| Route/method | Access rule |
|---|---|
| Swagger UI and OpenAPI document paths | Public |
| `POST /api/auth/register` | Public |
| `POST /api/auth/login` | Public |
| `POST /api/webhooks/*` | Public |
| `PUT /api/webhooks/*` | Public |
| `PATCH /api/webhooks/*` | Public |
| All other requests | Authentication required |

Public webhook receiver methods are intentionally accessible without a user JWT so external services can deliver webhook events. Management endpoints remain subject to authentication unless they match the public receiver patterns.

### 9.2 Stateless session policy

The configuration uses:

```java
.sessionManagement(session -> session
    .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
)
```

The server does not rely on an HTTP session to remember the authenticated user between requests. Clients send the bearer token with each protected request, and the JWT filter establishes authentication for that request.

### 9.3 Custom filter placement

The configuration adds both custom filters before `UsernamePasswordAuthenticationFilter`.

The rate-limit filter is also wrapped in a `FilterRegistrationBean` with registration disabled. This prevents it from being independently registered as a servlet filter in addition to its placement in the Spring Security chain.

The JWT filter is instantiated in the `securityFilterChain` bean using `JwtService` and `UserAccountRepository`. The detailed token parsing and account validation logic is covered in the authentication/security chapter.

## 10. Controller, service, repository and database responsibilities

The common responsibility split is:

| Layer | Responsibility | Should generally avoid |
|---|---|---|
| Controller | HTTP routes, request binding, response status/body | Complex business workflows and direct SQL |
| Service | Business rules, orchestration, transaction/use-case logic | HTTP-specific routing concerns |
| Repository | Persistence queries and database operations | Owning the whole business workflow |
| Entity | Persistent state and ORM mapping | Acting as the public API contract by default |
| DTO | External request/response data shape | Owning persistence behavior |

This separation reduces coupling. For example, a controller can change its HTTP route without necessarily changing the database query, and a repository query can be optimized without moving business rules into the controller.

TraceNest uses this pattern broadly, but the uploaded source also contains some controller methods that return entity objects directly. That is an implementation detail to keep in mind; the separation is not perfectly uniform across every endpoint.

## 11. Outbound HTTP client configuration

**File:** `config/OutboundHttpClientConfig.java`

TraceNest declares a shared Apache HttpClient 5 `CloseableHttpClient` bean. This client is injected into services that make outbound HTTP requests.

The configuration includes:

| Setting | Current value | Meaning |
|---|---:|---|
| Connect timeout | 5 seconds | Maximum time allowed to establish a connection. |
| Socket timeout | 20 seconds | Socket inactivity/read timeout in the connection configuration. |
| Connection request timeout | 5 seconds | Maximum wait to lease a connection from the pool. |
| Default response timeout | 20 seconds | Default response wait setting. |
| Maximum total pooled connections | 100 | Total connection pool limit. |
| Maximum connections per route | 20 | Per-destination route pool limit. |
| Connection time to live | 60 seconds | Maximum lifetime configured for a pooled connection. |
| Idle connection eviction | 30 seconds | Idle connections are eligible for eviction after this duration. |

Other important settings:

- redirects are disabled;
- automatic retries are disabled;
- expired connections are evicted;
- a custom `ValidatedDnsResolver` is attached to the connection manager.

### 11.1 Why use a shared pooled client?

Creating a new HTTP client for every request can repeatedly incur connection setup costs and prevents reuse of pooled connections.

A shared client with a connection manager can reuse connections and control resource consumption through pool limits and timeouts.

### 11.2 Why disable redirects?

A redirect can cause an HTTP client to make another request to a different destination. In a backend that accepts user-supplied URLs, following redirects automatically can complicate destination validation and SSRF defenses.

TraceNest disables automatic redirect handling so a redirect response is not silently followed by this client.

### 11.3 Why disable automatic retries?

Retries can repeat a request after a failure. For arbitrary outbound requests, repeating a non-idempotent operation may cause duplicate side effects. Disabling automatic retries makes retry behavior explicit to the calling service.

### 11.4 DNS validation and limitations

The configured `ValidatedDnsResolver` delegates hostname resolution to `UrlSafetyValidator.resolvePublicAddresses(...)`. This checks resolved addresses before they are used by the Apache connection manager.

This is an application-level SSRF defense. It should not be described as a complete substitute for network-level egress restrictions. DNS behavior, pooled connection reuse, infrastructure routing, and public services with sensitive side effects still require careful treatment.

The detailed URL validation rules and threat analysis belong in the security chapter.

## 12. OpenAPI and Swagger configuration

**File:** `config/OpenApiConfig.java`

This class provides:

- API title: `TraceNest API`;
- API version: `1.0.0`;
- API description;
- HTTP Bearer security scheme named `Bearer Authentication`;
- JWT format label;
- an `OpenApiCustomizer` bean.

The customizer iterates through documented paths and operations. It adds a Bearer security requirement except for:

- `/api/auth/register`;
- `/api/auth/login`;
- POST, PUT, and PATCH operations under `/api/webhooks/`.

This causes Swagger UI to indicate which documented operations require a JWT.

**Important distinction:** OpenAPI security metadata documents the expected authentication behavior. It does not enforce access control. Enforcement is performed by `SecurityConfig` and the Spring Security filter chain.

The OpenAPI customizer's public-operation exclusions should be kept aligned with actual Spring Security route rules. If route rules change, update both places.

## 13. Exception handling and HTTP response lifecycle

**File:** `exception/GlobalExceptionHandler.java`

The class uses `@RestControllerAdvice` and `@ExceptionHandler` methods to translate selected exceptions into HTTP responses.

Current handling includes:

| Exception | Response |
|---|---|
| `ResourceNotFoundException` | 404 Not Found |
| `MethodArgumentNotValidException` | 400 Validation Failed, with field errors |
| `ConstraintViolationException` | 400 Constraint Violation |
| `HttpMessageNotReadableException` | 400 Invalid Request Body |
| `InvalidMonitorUrlException` | 400 Invalid Monitor URL |
| `ResponseStatusException` | Status derived from the exception |
| Other `Exception` | 500 Internal Server Error with a generic client message |

Unexpected exceptions are logged with the exception stack trace, while the response body uses a generic message rather than exposing internal details.

Spring Security authentication failures can be handled by the configured authentication entry point in the security filter chain; they do not necessarily pass through the MVC `@RestControllerAdvice` path.

The detailed error response contract and logging decisions are covered in the cross-cutting engineering chapter.

## 14. Why this foundation instead of manual wiring?

An alternative would be to manually instantiate controllers, services, repositories, HTTP clients, and configuration objects. That would require application code to manage object creation, dependency relationships, and lifecycle.

TraceNest uses Spring's dependency injection and auto-configuration because:

- dependencies are declared explicitly in constructors or configuration methods;
- infrastructure is configured in one place;
- Spring manages bean lifecycle;
- Spring Boot integrates the web server, persistence, validation, and security infrastructure;
- components can be tested with dependencies supplied through constructors or test configuration.

The trade-off is framework conventions and lifecycle behavior that developers must understand. Debugging requires knowing which objects are Spring beans, how they are discovered, and which configuration controls them.

## 15. Interview-ready explanations

### Q1. How does your Spring Boot backend start?

**Answer:**

> The JVM starts at `BackendApplication.main()`, which calls `SpringApplication.run()`. The class is annotated with `@SpringBootApplication`, so Spring Boot performs auto-configuration and component scanning from the root backend package. Spring creates the application context, initializes configured beans and infrastructure such as repositories, security and the outbound HTTP client, initializes database migration and validation infrastructure, and starts the embedded web server. `@EnableScheduling` activates the scheduled monitoring infrastructure.

### Q2. What is dependency injection, and how do you use it?

**Answer:**

> Dependency injection means an object receives its dependencies from an external container instead of constructing them itself. TraceNest uses Spring-managed components and constructor injection. For example, a service declares the repository it needs in its constructor, and Spring supplies the repository bean. This makes dependencies explicit, supports immutability with final fields, and improves testability.

### Q3. Why is the main application class in the root package?

**Answer:**

> Spring Boot's default component scan starts from the package containing the main application class and scans its subpackages. Keeping `BackendApplication` in `com.tracenest.backend` allows Spring to discover the config, controller, service, repository, security and other packages under that root.

### Q4. Why did you use Flyway with Hibernate `validate`?

**Answer:**

> Flyway manages explicit, version-controlled schema migrations. Hibernate's `validate` mode checks that the database schema matches the entity mappings without silently creating or altering tables. This makes schema changes reviewable and helps detect mapping/schema mismatches during startup.

### Q5. Why disable Open EntityManager in View?

**Answer:**

> Disabling Open EntityManager in View encourages database access to remain within service and transaction boundaries. It reduces the chance that response serialization or controller code triggers unexpected lazy loading after business logic has completed.

### Q6. Why use a pooled outbound HTTP client?

**Answer:**

> Monitoring checks and API test execution make outbound HTTP requests. A shared pooled client can reuse connections and centralize connection limits and timeout policies. TraceNest also disables automatic redirects and retries to keep destination changes and repeated side effects explicit.

### Q7. What is the difference between OpenAPI security and Spring Security?

**Answer:**

> OpenAPI security describes authentication requirements in the API documentation and controls Swagger's lock indicators and authorization behavior. Spring Security enforces authentication and authorization at runtime. Documentation metadata does not protect an endpoint by itself.

### Q8. Why use a stateless security configuration?

**Answer:**

> TraceNest uses bearer JWT authentication. The client sends the token with each protected request, and the server validates it for that request instead of relying on an HTTP session to preserve login state.

## 16. Source files covered

This chapter was prepared from:

- `BackendApplication.java`
- `application.properties`
- `pom.xml`
- `config/SecurityConfig.java`
- `config/OutboundHttpClientConfig.java`
- `config/OpenApiConfig.java`
- security filter and URL/DNS resolver source
- `exception/GlobalExceptionHandler.java`

The next chapters will cover the actual business module implementations and database relationships in greater depth.
