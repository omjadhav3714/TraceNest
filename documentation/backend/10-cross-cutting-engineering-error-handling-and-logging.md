
# TraceNest Backend — Document 10
# Cross-Cutting Engineering, Error Handling and Logging

**Technology Stack:** Java 17, Spring Boot 4.2.0, Spring Security, Spring Data JPA, PostgreSQL, Apache HttpClient 5, Jakarta Validation, Springdoc OpenAPI

---

# 1. Purpose and Scope

TraceNest contains multiple independent business modules:

1. Authentication and user management.
2. API monitoring.
3. Webhook inspection and replay.
4. API testing.
5. Saved requests and collections.
6. Environment management.
7. Incident management.
8. Notifications.
9. Dashboard and analytics.

Although these modules solve different problems, they share several technical requirements.

For example:

- Every module needs consistent error responses.
- Incoming requests need validation.
- Protected endpoints need authentication.
- Users must not access another user's resources.
- Outbound HTTP requests need security controls.
- Application failures need useful logs.
- API documentation should be accessible in a consistent format.
- Repeated requests to sensitive authentication endpoints should be controlled.

These shared capabilities are called cross-cutting concerns.

This document explains how TraceNest implements them.

---

# 2. What Are Cross-Cutting Concerns?

A cross-cutting concern is functionality that affects multiple parts of an application.

For example, exception handling is not specific to monitoring or webhooks.

Any controller or service can encounter an exception.

Similarly, logging is useful across every module.

Without shared components, each module would implement these concerns independently.

That would create duplication and inconsistent behavior.

TraceNest centralizes these responsibilities wherever practical.

```text
                  TraceNest Backend
                         |
       +-----------------+-----------------+
       |                 |                 |
       v                 v                 v
  Monitoring          Webhooks         API Testing
       |                 |                 |
       +-----------------+-----------------+
                         |
                         v
              Cross-Cutting Components
                         |
       +-----------------+-----------------+
       |                 |                 |
       v                 v                 v
  Exception          Logging          Security
  Handling                           Controls
       |                 |                 |
       +-----------------+-----------------+
                         |
                         v
                 Shared Configuration
```

---

# 3. Package Structure

The relevant packages are:

```text
com.tracenest.backend
    |
    +-- config
    |      |
    |      +-- SecurityConfig
    |      +-- OutboundHttpClientConfig
    |      +-- OpenAPI configuration
    |      +-- Other application configuration
    |
    +-- exception
    |      |
    |      +-- GlobalExceptionHandler
    |      +-- ResourceNotFoundException
    |      +-- InvalidMonitorUrlException
    |      +-- Other custom exceptions
    |
    +-- security
    |      |
    |      +-- JwtAuthenticationFilter
    |      +-- RateLimitFilter
    |      +-- UrlSafetyValidator
    |      +-- ValidatedDnsResolver
    |
    +-- controller
    |      |
    |      +-- Feature controllers
    |
    +-- service
    |      |
    |      +-- Feature services
    |
    +-- utils
           |
           +-- Shared utility classes
```

The package structure separates business functionality from infrastructure and shared engineering functionality.

The exact class location should always be verified against the current source tree before moving or renaming files.

---

# 4. Centralized Exception Handling

## 4.1 Why Centralized Exception Handling?

Consider an API with several controllers.

Without centralized exception handling, each controller might implement its own `try-catch` blocks.

For example:

```java
try {
    return service.getMonitor(id);
} catch (Exception exception) {
    return ResponseEntity
            .status(500)
            .body("Something went wrong");
}
```

Repeating this pattern creates problems:

- Duplicate code.
- Inconsistent HTTP status codes.
- Different response formats.
- Accidental exposure of internal exception details.
- Difficult maintenance.

TraceNest uses a centralized exception-handling approach.

Main class:

```text
exception/GlobalExceptionHandler.java
```

It uses Spring's `@RestControllerAdvice` mechanism.

This allows exception handling to be applied across controllers.

## 4.2 How @RestControllerAdvice Works

`@RestControllerAdvice` combines controller advice with response-body behavior.

When an exception is thrown during controller request processing, Spring looks for a matching exception handler.

The handler creates the appropriate HTTP response.

Conceptually:

```text
HTTP Request
     |
     v
Controller
     |
     v
Service
     |
     v
Exception Occurs
     |
     v
GlobalExceptionHandler
     |
     v
HTTP Error Response
```

The controller does not need to manually convert every exception into a response.

---

# 5. Exception Types Handled by TraceNest

The global exception handler handles different categories of failures.

## 5.1 ResourceNotFoundException

Used when a requested resource does not exist or is not accessible through the relevant owner-scoped lookup.

Example:

```java
throw new ResourceNotFoundException("Monitor not found");
```

Expected response:

```text
HTTP 404 Not Found
```

Typical situations:

- Monitor does not exist.
- Incident does not exist.
- Saved request does not exist.
- Environment does not exist.
- Notification does not exist.
- Resource belongs to another user and the owner-scoped lookup does not find it.

Returning 404 for an inaccessible owner-scoped resource also avoids unnecessarily revealing whether another user's resource exists.

## 5.2 MethodArgumentNotValidException

Used when request-body validation fails.

For example, a request DTO may contain:

```java
@NotBlank
private String name;
```

If the client submits an empty name, validation fails before the controller's normal business logic proceeds.

The exception handler returns:

```text
HTTP 400 Bad Request
```

The response includes validation information identifying the invalid fields.

Conceptually:

```json
{
  "message": "Validation Failed",
  "errors": {
    "name": "must not be blank"
  }
}
```

The precise response fields depend on the implemented response structure.

## 5.3 ConstraintViolationException

Used for constraint violations such as invalid method parameters.

For example, a controller parameter may have:

```java
@Min(1)
private int interval;
```

If the supplied value violates the constraint, the application returns:

```text
HTTP 400 Bad Request
```

## 5.4 HttpMessageNotReadableException

This exception occurs when Spring cannot read the incoming request body.

Examples:

- Malformed JSON.
- Invalid JSON structure.
- Missing required body.
- Incorrect data type.

TraceNest converts this into a client-facing 400 response rather than exposing an internal parsing stack trace.

## 5.5 InvalidMonitorUrlException

Used when a monitor URL fails the application's URL validation rules.

The response is:

```text
HTTP 400 Bad Request
```

This communicates that the submitted URL is invalid rather than presenting the problem as an unexpected server failure.

## 5.6 ResponseStatusException

Spring's `ResponseStatusException` can represent errors with an explicit HTTP status.

The global handler derives the response status from the exception.

This allows service or controller code to communicate an intentional HTTP error without duplicating response construction.

## 5.7 Generic Exception Handler

The generic exception handler catches unexpected exceptions.

The application logs the exception and returns a generic HTTP 500 response.

It does not expose internal stack traces, SQL details or implementation information to the client.

This is important because exception messages can contain sensitive implementation details.

---

# 6. Why Different Exceptions Need Different HTTP Status Codes

HTTP status codes communicate the category of failure.

| HTTP status | Meaning | TraceNest example |
|---|---|---|
| 400 | Bad Request | Invalid request body or validation failure |
| 401 | Unauthorized | Missing or invalid authentication |
| 403 | Forbidden | Authenticated user lacks permission |
| 404 | Not Found | Requested resource unavailable |
| 409 | Conflict | Duplicate registration |
| 429 | Too Many Requests | Rate limit exceeded |
| 500 | Internal Server Error | Unexpected backend failure |

Not every failure should become HTTP 500.

For example, invalid input is not a server failure.

A clear status code helps clients decide whether to correct the request, authenticate, retry later or report an application problem.

---

# 7. Validation at the API Boundary

Validation is performed at the API boundary before invalid input reaches deeper business logic.

TraceNest uses Jakarta Bean Validation annotations in request DTOs.

Common examples include:

```java
@NotBlank
@NotNull
@Email
@Size
@Min
@Max
```

A controller can trigger DTO validation using:

```java
@Valid
```

Example:

```java
@PostMapping
public ResponseEntity<?> create(
        @Valid @RequestBody CreateRequest request) {

    return ResponseEntity.ok(service.create(request));
}
```

The actual annotations depend on the individual DTO.

## 7.1 Why Validate at the Boundary?

Invalid input should be rejected as early as possible.

This avoids unnecessary database queries and business processing.

For example:

```text
Invalid Request
      |
      v
DTO Validation
      |
      v
HTTP 400 Response
```

The service should still enforce business rules.

Bean Validation cannot replace business validation.

For example:

- `@NotBlank` can ensure a name is not empty.
- A service must still verify that a referenced resource belongs to the authenticated user.
- A service must still verify that a state transition is valid.

The two forms of validation solve different problems.

---

# 8. Logging Strategy

TraceNest uses SLF4J with Spring Boot's logging infrastructure.

The application configuration includes:

```properties
logging.level.root=INFO
logging.level.com.tracenest.backend=INFO
logging.level.org.springframework=WARN
logging.level.org.hibernate=WARN
logging.level.org.flywaydb=INFO
```

The console logging pattern is:

```properties
logging.pattern.console=%d{yyyy-MM-dd HH:mm:ss} %-5level [%thread] %logger{36} - %msg%n
```

This provides:

- Timestamp.
- Log level.
- Thread name.
- Logger name.
- Log message.

Example:

```text
2026-12-08 11:30:00 INFO  [main] c.t.b.BackendApplication - Started BackendApplication
```

The exact message depends on the class and event.

## 8.1 Why SLF4J?

SLF4J provides a logging abstraction.

Application classes can use a consistent logging API without being tightly coupled to one logging implementation.

Spring Boot provides the underlying logging infrastructure.

## 8.2 Log Levels

| Level | Purpose |
|---|---|
| TRACE | Very detailed diagnostic information |
| DEBUG | Development and troubleshooting details |
| INFO | Important application events |
| WARN | Unexpected or potentially problematic conditions |
| ERROR | Failures requiring investigation |

TraceNest currently uses INFO as the normal application logging level.

Spring Framework and Hibernate logs are reduced to WARN to avoid excessive console output.

Flyway remains at INFO so migration activity is visible.

## 8.3 Logging Exceptions

Unexpected exceptions should be logged with the exception object so the stack trace is available.

Conceptually:

```java
logger.error("Unexpected application error", exception);
```

The API response should remain generic.

The log contains diagnostic details for developers, while the HTTP response avoids exposing those details to clients.

## 8.4 Why Not Return Stack Traces to Clients?

Stack traces can expose:

- Internal package names.
- Class names.
- Database details.
- File paths.
- Implementation structure.
- Potentially sensitive exception messages.

Returning these details is unnecessary for normal API consumers.

The client needs a meaningful error response, not the internal debugging trace.

---

# 9. Rate Limiting

TraceNest implements an application-level rate limiter for authentication endpoints.

Main class:

```text
security/RateLimitFilter.java
```

It is integrated through:

```text
config/SecurityConfig.java
```

## 9.1 Why Rate Limiting?

Authentication endpoints are sensitive.

An attacker could repeatedly submit login attempts or registration requests.

Rate limiting restricts repeated requests within a time window.

TraceNest currently applies this rule:

```text
Maximum requests: 5
Time window:      60 seconds
```

The limiter applies to:

```text
POST /api/auth/login
POST /api/auth/register
```

## 9.2 Rate Limiting Logic

The filter uses an in-memory `ConcurrentHashMap`.

The key combines:

```text
Remote IP + Request Path
```

Conceptually:

```text
192.0.2.10:/api/auth/login
192.0.2.10:/api/auth/register
```

These are separate rate-limit buckets.

The filter tracks the current time window and request count.

When the limit is exceeded, the application returns:

```text
HTTP 429 Too Many Requests
```

The response also includes a `Retry-After` header and a JSON error body.

## 9.3 Why ConcurrentHashMap?

The application can process multiple requests simultaneously.

A normal HashMap is not designed for concurrent updates from multiple request threads.

ConcurrentHashMap provides thread-safe operations for the shared in-memory rate-limit state.

## 9.4 Stale Entry Cleanup

The map should not grow indefinitely as new IP addresses make requests.

TraceNest periodically evicts stale windows.

The cleanup is triggered after a number of requests rather than starting a separate scheduled cleanup task.

## 9.5 Filter Registration

The rate-limit filter is added to the Spring Security filter chain before `UsernamePasswordAuthenticationFilter`.

A `FilterRegistrationBean` disables its independent servlet-container registration.

This prevents the same filter from being executed twice through two different registration mechanisms.

## 9.6 Limitations

The current implementation is in-memory.

This means:

- Restarting the application resets the counters.
- Each application instance maintains its own counters.
- Multiple instances do not share rate-limit state.
- A distributed deployment would need shared storage or a gateway-level limiter.
- IP identification must be configured carefully when the application is behind a reverse proxy.

For the current single-instance portfolio deployment, the in-memory implementation is a reasonable starting point.

---

# 10. SSRF Protection

One of the most important security concerns in TraceNest is Server-Side Request Forgery (SSRF).

TraceNest allows users to submit URLs for:

- API monitoring.
- API testing.
- Webhook replay destinations.

The backend then makes outbound HTTP requests to those URLs.

This creates a security risk.

A malicious user could attempt to make the backend connect to internal services rather than public APIs.

For example:

```text
http://localhost:8080
http://127.0.0.1
http://192.168.1.10
```

These addresses may expose internal application or infrastructure services.

TraceNest implements URL validation to reduce this risk.

Main class:

```text
security/UrlSafetyValidator.java
```

---

# 11. URL Safety Validation

The validator performs multiple checks.

## 11.1 Allowed Protocols

Only HTTP and HTTPS are accepted.

Other schemes are rejected.

For example:

```text
http://example.com
https://example.com
```

are valid protocol types.

A non-HTTP scheme is rejected.

## 11.2 Host Validation

The URL must contain a valid host.

URLs containing user information or fragments are rejected.

## 11.3 Restricted Hostnames

The validator rejects local or reserved-style hostnames, including:

```text
localhost
*.localhost
*.local
*.internal
*.test
*.invalid
*.example
```

This prevents common attempts to reach internal or non-public hostnames.

## 11.4 Port Restrictions

Only the following ports are accepted:

```text
80
443
```

An unspecified port is also allowed.

This reduces the ability to target arbitrary internal services through unusual ports.

## 11.5 IP Address Validation

The validator resolves the hostname and checks the resulting IP addresses.

It rejects addresses that are not considered public.

The IPv4 restrictions include ranges such as:

```text
0.0.0.0/8
10.0.0.0/8
100.64.0.0/10
127.0.0.0/8
169.254.0.0/16
172.16.0.0/12
192.0.0.0/24
192.0.2.0/24
192.88.99.0/24
192.168.0.0/16
198.18.0.0/15
198.51.100.0/24
203.0.113.0/24
224.0.0.0/4
240.0.0.0/4
```

IPv6 validation is also implemented.

It permits only the selected global-unicast range and rejects special-purpose, documentation, transition and non-public ranges covered by the validator.

The policy includes rejection of:

- IPv6 loopback.
- IPv6 unique-local addresses.
- IPv6 link-local addresses.
- IPv6 documentation addresses.
- IPv4-mapped IPv6 addresses.
- Restricted transition ranges.

The validator rejects a hostname if any resolved address fails its public-address policy.

---

# 12. DNS Validation and ValidatedDnsResolver

Class:

```text
security/ValidatedDnsResolver.java
```

This class implements Apache HttpClient's DNS resolver interface.

Its responsibility is to connect URL validation with outbound HTTP hostname resolution.

The resolver delegates hostname resolution to:

```java
UrlSafetyValidator.resolvePublicAddresses(host)
```

The returned addresses are the validated addresses.

This is important because validating a hostname and then independently resolving it again for the actual connection can introduce a DNS-rebinding gap.

The resolver is designed to avoid performing an unrelated second lookup after validation.

## 12.1 Why Is DNS Validation Important?

Consider:

```text
api.example.com
```

At validation time, the hostname could resolve to a public IP.

If the application performs another DNS lookup when connecting, the hostname could resolve differently.

A malicious DNS configuration could attempt to return a private IP during the later lookup.

This is one form of DNS rebinding.

Connecting using the validated resolution is stronger than validating a hostname and then allowing an unrelated resolver to choose the destination.

## 12.2 Remaining Limitation

Application-level validation is not a complete replacement for network-level egress controls.

Production deployment should also consider:

- Firewall rules.
- Container network restrictions.
- Cloud network policies.
- Private network isolation.
- DNS and proxy configuration.

SSRF protection is strongest when application validation and infrastructure-level restrictions work together.

---

# 13. Shared Outbound HTTP Client Configuration

Main class:

```text
config/OutboundHttpClientConfig.java
```

TraceNest uses Apache HttpClient 5 for shared outbound HTTP operations.

The configuration creates a reusable HTTP client with a connection pool and security-related settings.

It is used by outbound operations such as:

- API monitoring.
- API testing.

Webhook replay currently has its own Java HTTP client implementation.

## 13.1 Why a Shared HTTP Client?

Without a shared client, each service might independently configure:

- Connection timeouts.
- Socket timeouts.
- Redirect behavior.
- Connection pooling.
- DNS resolution.
- Retry behavior.

That would make the behavior inconsistent.

A shared configuration centralizes the common outbound HTTP settings.

It also makes future changes easier to maintain.

---

# 14. Connection Pool Configuration

The connection manager is configured with:

```text
Maximum total connections: 100
Maximum connections per route: 20
```

A connection pool allows connections to be reused instead of creating a new connection for every outbound request.

## 14.1 Why Connection Pooling?

Creating a new connection for every request adds overhead.

A connection pool can reuse available connections.

Benefits:

- Lower connection setup overhead.
- Better resource utilization.
- Improved throughput under concurrent workloads.

## 14.2 Why Have a Per-Route Limit?

A single destination should not consume every available connection.

The per-route limit controls the number of concurrent connections to one route.

This helps distribute connection capacity across destinations.

---

# 15. Outbound HTTP Timeouts

The shared client uses these configured limits:

| Setting | Value |
|---|---:|
| Connection timeout | 5 seconds |
| Socket timeout | 20 seconds |
| Connection lease timeout | 5 seconds |
| Response timeout | 20 seconds |
| Connection TTL | 60 seconds |
| Idle connection eviction | 30 seconds |

## 15.1 Connection Timeout

Maximum time allowed to establish a connection.

If a destination cannot be reached within the configured limit, the operation fails.

## 15.2 Socket Timeout

Controls the waiting time for socket-level data activity.

## 15.3 Connection Lease Timeout

Controls how long the application waits to obtain a connection from the pool.

If the pool is exhausted, a request should not wait indefinitely.

## 15.4 Response Timeout

Limits how long the application waits for the response.

## 15.5 Connection TTL

Limits the lifetime of pooled connections.

## 15.6 Idle Connection Eviction

Unused connections are removed after the configured idle period.

This prevents idle connections from being retained indefinitely.

---

# 16. Redirects and Retries

The shared HTTP client disables automatic redirects.

It also disables automatic retries.

## 16.1 Why Disable Redirects?

Suppose the user submits:

```text
https://public-api.example.com
```

The server could respond with a redirect to:

```text
http://127.0.0.1:8080
```

If the HTTP client follows redirects automatically, the backend could connect to a destination that was not directly submitted and validated.

Disabling redirects avoids silently following that second destination.

## 16.2 Why Disable Automatic Retries?

Automatic retries can create unexpected repeated requests.

For API monitoring and testing, repeated outbound requests can:

- Increase load on the target.
- Cause duplicate side effects.
- Distort response-time measurements.
- Make debugging more difficult.

Disabling automatic retries keeps request execution behavior predictable.

A retry policy can be introduced later where the operation is safe and idempotency is understood.

---

# 17. Why Webhook Replay Uses a Separate HTTP Client

The webhook replay module currently uses Java's built-in `HttpClient`.

Its configuration includes:

```text
Connection timeout: 5 seconds
Request timeout: 15 seconds
HTTP version: HTTP/1.1
Redirects: Disabled
```

This differs from the shared Apache client.

It is important to document this distinction accurately.

The shared outbound Apache client is used by monitoring and API testing.

Webhook replay has its own implementation and timeout configuration.

A future engineering improvement could unify these outbound paths behind one shared HTTP-client abstraction so that DNS validation, timeouts, connection handling and security policies remain consistent.

Until then, both implementations need their own security review.

---

# 18. Security Filter Chain

Main configuration:

```text
config/SecurityConfig.java
```

The security configuration defines how incoming HTTP requests are authenticated and authorized.

It integrates:

- JWT authentication.
- Rate limiting.
- Stateless session behavior.
- Password encoding.
- Public endpoint rules.

## 18.1 Stateless Authentication

TraceNest uses JWT-based authentication.

The backend does not depend on a server-side HTTP session for normal API authentication.

The configuration uses stateless session management.

The client sends the JWT with protected requests:

```http
Authorization: Bearer <token>
```

The JWT filter validates the token and establishes the authenticated principal.

## 18.2 Public Routes

The following route categories are public:

- Swagger UI and OpenAPI documentation.
- POST `/api/auth/register`.
- POST `/api/auth/login`.
- POST `/api/webhooks/*`.
- PUT `/api/webhooks/*`.
- PATCH `/api/webhooks/*`.

The webhook receiver is public at the Spring Security layer because external services must be able to send webhook events.

However, the receiver still validates the endpoint token.

All other routes require authentication unless explicitly configured otherwise.

## 18.3 Why Is the Webhook Receiver Public?

A third-party service sending a webhook does not normally have a TraceNest user JWT.

Instead, TraceNest provides a unique webhook endpoint token.

The receiver uses that token to identify the destination endpoint.

The distinction is:

```text
Webhook Management APIs
        |
        v
JWT Authentication

Public Webhook Receiver
        |
        v
Webhook Endpoint Token
```

Public does not mean unrestricted.

The receiver still performs endpoint-token validation and applies its own request-processing rules.

---

# 19. Password Encoding

TraceNest uses BCrypt through:

```java
new BCryptPasswordEncoder(12)
```

BCrypt is a password-hashing algorithm designed to make password verification computationally expensive.

The value `12` configures the BCrypt work factor.

## 19.1 Why Not Store Plaintext Passwords?

Plaintext password storage would expose user credentials if the database were compromised.

Password hashes are stored instead.

During login:

1. The user submits a password.
2. The application retrieves the stored hash.
3. BCrypt verifies the submitted password against the hash.
4. Authentication succeeds or fails.

The original password is not stored in the database.

## 19.2 Why BCrypt?

BCrypt is a widely used password-hashing algorithm with an adjustable computational cost.

The cost factor can be increased as hardware capabilities change.

---

# 20. OpenAPI and Swagger Documentation

TraceNest uses OpenAPI documentation to describe its REST APIs.

The documentation provides a machine-readable API specification and an interactive Swagger UI.

The purpose is to make it easier to:

- Discover endpoints.
- Understand request DTOs.
- Inspect response structures.
- Understand required parameters.
- Test endpoints during development.
- Share API contracts with frontend developers.

The Swagger UI and OpenAPI endpoints are explicitly permitted by the security configuration.

## 20.1 Why OpenAPI?

Without API documentation, developers need to inspect controller code to understand available routes.

OpenAPI provides a standardized description of the API.

This is particularly useful when TraceNest has multiple clients, such as a web dashboard and a mobile application.

## 20.2 Why Keep API Documentation Separate From Technical Documentation?

OpenAPI describes the external API contract.

Technical documentation explains internal implementation.

For example:

| API Documentation | Technical Documentation |
|---|---|
| Endpoint URL | Controller responsibility |
| HTTP method | Service execution flow |
| Request DTO | Validation and business rules |
| Response DTO | Repository interaction |
| Status code | Exception-handling behavior |

TraceNest maintains both because they solve different documentation requirements.

---

# 21. Environment-Based Configuration

TraceNest avoids hardcoding deployment-specific values directly into the application.

The current `application.properties` contains:

```properties
spring.application.name=tracenest

spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/tracenest}
spring.datasource.username=${DB_USERNAME:tracenest}
spring.datasource.password=${DB_PASSWORD}

spring.jpa.hibernate.ddl-auto=validate
spring.jpa.show-sql=false
spring.jpa.open-in-view=false

tracenest.webhook.base-url=${WEBHOOK_BASE_URL:http://localhost:8080/api/webhooks/}

tracenest.jwt.secret=${JWT_SECRET}
tracenest.jwt.expiration-ms=${JWT_EXPIRATION_MS:86400000}

spring.flyway.enabled=true
spring.flyway.baseline-on-migrate=false
spring.flyway.baseline-version=1
spring.flyway.baseline-description=Existing TraceNest schema

logging.level.root=INFO
logging.level.com.tracenest.backend=INFO
logging.level.org.springframework=WARN
logging.level.org.hibernate=WARN
logging.level.org.flywaydb=INFO
logging.pattern.console=%d{yyyy-MM-dd HH:mm:ss} %-5level [%thread] %logger{36} - %msg%n
```

Sensitive values such as the database password and JWT secret are supplied through environment variables.

Never commit real secrets to source control.

## 21.1 Why Environment Variables?

The same application can run in different environments without changing source code.

For example:

```text
Local Development
       |
       v
Local PostgreSQL

Docker
       |
       v
Container PostgreSQL

Production
       |
       v
Production Database
```

Each environment supplies its own configuration.

This is important for containerization and deployment.

---

# 22. Database Schema Validation

TraceNest uses:

```properties
spring.jpa.hibernate.ddl-auto=validate
```

This tells Hibernate to validate the entity mappings against the existing database schema.

It does not ask Hibernate to automatically create or modify the schema.

Database changes are managed through Flyway migrations.

## 22.1 Why Not ddl-auto=update?

Automatically updating the schema can be convenient during early development.

However, it gives less explicit control over schema changes.

Flyway provides versioned migration files that can be reviewed and applied in a controlled order.

The responsibilities are separated:

```text
Flyway
  |
  v
Creates and changes database schema

Hibernate validate
  |
  v
Checks entity mappings against schema
```

This makes database changes more predictable.

---

# 23. How These Components Work Together

Consider a user submitting a request to create an API monitor.

```text
Client
  |
  v
HTTP Request
  |
  v
Security Filter Chain
  |
  +--> RateLimitFilter
  |
  +--> JwtAuthenticationFilter
  |
  v
Controller
  |
  v
DTO Validation
  |
  v
Service
  |
  +--> Owner Validation
  |
  +--> URL Safety Validation
  |
  v
Repository
  |
  v
PostgreSQL
  |
  v
Response
```

If an error occurs:

```text
Exception
   |
   v
GlobalExceptionHandler
   |
   +--> Select HTTP Status
   |
   +--> Build Error Response
   |
   +--> Log Unexpected Failure
   |
   v
Client
```

For an outbound API request:

```text
Service
   |
   v
UrlSafetyValidator
   |
   v
ValidatedDnsResolver
   |
   v
Outbound HTTP Client
   |
   v
External API
```

These shared components help maintain consistent behavior across business modules.

---

# 24. Important Security Limitations

The current implementation provides several security protections, but it should not be described as completely hardened for every production environment.

Important limitations include:

## 24.1 In-Memory Rate Limiting

Rate-limit state is not shared across multiple application instances.

A distributed deployment needs shared rate-limit storage or gateway-level enforcement.

## 24.2 DNS and Network-Level Protection

Application-level DNS validation reduces SSRF risk, but network-level egress restrictions are still important.

## 24.3 Webhook Replay Client

Webhook replay uses a separate Java HTTP client rather than the shared Apache client.

Its security behavior should be maintained and reviewed separately.

## 24.4 Logging Sensitive Data

Logs must not contain:

- Passwords.
- JWT secrets.
- Raw authentication tokens.
- Full sensitive webhook payloads.
- Private API credentials.

Logging should focus on diagnostic information without exposing user secrets.

## 24.5 Secret Rotation

The application uses environment-based secrets.

A production deployment should also define a secure secret-rotation process.

## 24.6 Proxy IP Handling

Rate limiting currently uses the remote IP available to the application.

When deployed behind a reverse proxy, forwarded client-IP headers must be trusted only from known proxy infrastructure.

Blindly trusting arbitrary forwarded headers would allow clients to manipulate their apparent IP address.

---

# 25. Why These Design Choices?

| Decision | Reason |
|---|---|
| `@RestControllerAdvice` | Centralized HTTP exception handling |
| Jakarta Validation | Reject invalid request data early |
| SLF4J | Consistent logging abstraction |
| `ConcurrentHashMap` | Thread-safe in-memory rate-limit state |
| Spring Security filters | Centralized authentication and request controls |
| BCrypt | Secure password hashing |
| Apache HttpClient 5 | Shared outbound HTTP configuration and pooling |
| URL safety validator | Reduce SSRF exposure |
| Custom DNS resolver | Use validated DNS resolutions for outbound requests |
| Redirects disabled | Avoid unvalidated redirect destinations |
| Retries disabled | Avoid unexpected repeated requests |
| Environment variables | Separate configuration from source code |
| Flyway | Version-controlled schema changes |
| Hibernate validate | Verify mappings without automatic schema mutation |
| OpenAPI | Standardized API contract documentation |

---

# 26. Interview-Ready Questions and Answers

## Q1. What are cross-cutting concerns?

**Answer:**

Cross-cutting concerns are technical responsibilities used across multiple business modules. Examples include logging, exception handling, authentication, validation and configuration. TraceNest centralizes these responsibilities to avoid duplicate implementations and maintain consistent behavior.

## Q2. Why did you use @RestControllerAdvice?

**Answer:**

I used `@RestControllerAdvice` to centralize exception handling across controllers. Instead of writing repetitive try-catch blocks in every controller, the application maps exceptions to consistent HTTP responses from one place.

## Q3. What is the difference between 400 and 500?

**Answer:**

HTTP 400 indicates that the request is invalid or cannot be processed because of client input. HTTP 500 indicates an unexpected server-side failure. TraceNest uses different exception handlers so clients receive meaningful status codes.

## Q4. Why should stack traces not be returned to clients?

**Answer:**

Stack traces can expose internal implementation details, database information and file paths. TraceNest logs unexpected exceptions internally and returns a generic error response to the client.

## Q5. How does your rate limiter work?

**Answer:**

TraceNest uses an in-memory ConcurrentHashMap keyed by remote IP and request path. Login and registration endpoints are limited to five requests per sixty-second window. When the limit is exceeded, the application returns HTTP 429 with a Retry-After header.

## Q6. What is SSRF?

**Answer:**

Server-Side Request Forgery occurs when an attacker manipulates a server into making requests to unintended destinations. Since TraceNest accepts URLs and performs outbound HTTP requests, it validates protocols, hostnames, ports and resolved IP addresses to reduce the risk of accessing internal services.

## Q7. Why is DNS validation important for SSRF protection?

**Answer:**

A hostname can resolve to different IP addresses at different times. Validating a hostname and then resolving it independently during connection can create a DNS-rebinding vulnerability. TraceNest uses a custom DNS resolver to connect using validated DNS results.

## Q8. Why disable redirects?

**Answer:**

A public URL could redirect to an internal address. If the HTTP client follows redirects automatically, it may connect to a destination that was never directly validated. Disabling redirects prevents this automatic behavior.

## Q9. Why disable automatic retries?

**Answer:**

Automatic retries can cause repeated requests and unintended side effects. For API testing and monitoring, predictable request execution is important. TraceNest disables automatic retries in its shared outbound HTTP client.

## Q10. Why use connection pooling?

**Answer:**

Connection pooling allows outbound HTTP connections to be reused. It reduces connection setup overhead and improves resource utilization when multiple requests are made.

## Q11. Why use BCrypt?

**Answer:**

BCrypt is a password-hashing algorithm with a configurable work factor. It makes password verification computationally expensive and avoids storing plaintext passwords.

## Q12. Why use stateless JWT authentication?

**Answer:**

TraceNest exposes REST APIs consumed by clients. JWT authentication allows the client to send a bearer token with each protected request without relying on a server-side HTTP session.

## Q13. Why use Flyway instead of Hibernate schema update?

**Answer:**

Flyway provides explicit, version-controlled database migrations. Hibernate's validate mode checks that entity mappings match the schema without automatically modifying the database. This provides better control over database changes.

## Q14. What is the limitation of your current rate limiter?

**Answer:**

It stores counters in application memory. This works for a single application instance, but multiple instances would maintain separate counters. A distributed deployment would need shared state or gateway-level rate limiting.

## Q15. What would you improve before production deployment?

**Answer:**

I would add network-level egress restrictions, distributed rate limiting, a formal secret-rotation process, centralized log collection, monitoring and alerting, and consistent outbound HTTP-client policies across monitoring, testing and webhook replay.

---

# 27. Source Files to Review

Review the following files in order.

## Exception Handling

1. `exception/GlobalExceptionHandler.java`
2. `exception/ResourceNotFoundException.java`
3. `exception/InvalidMonitorUrlException.java`
4. Other custom exception classes.

## Security

5. `config/SecurityConfig.java`
6. `security/JwtAuthenticationFilter.java`
7. `security/RateLimitFilter.java`

## SSRF Protection

8. `security/UrlSafetyValidator.java`
9. `security/ValidatedDnsResolver.java`

## Outbound HTTP

10. `config/OutboundHttpClientConfig.java`
11. `MonitoringEngineService.java`
12. `ApiTestingService.java`
13. `WebhookReplayService.java`

## Application Configuration

14. `src/main/resources/application.properties`
15. `pom.xml`

## Database Migration

16. `src/main/resources/db/migration/V1__initial_schema.sql`

## API Documentation

17. OpenAPI configuration, if present.
18. Swagger/OpenAPI dependency configuration in `pom.xml`.

---

# 28. Final Mental Model

Remember the cross-cutting architecture as follows:

```text
                  Incoming Request
                         |
                         v
                 Spring Security
                         |
          +--------------+--------------+
          |              |              |
          v              v              v
      JWT Filter     Rate Limiter   Public Route
          |              |              |
          +--------------+--------------+
                         |
                         v
                    Controller
                         |
                         v
                    Validation
                         |
                         v
                      Service
                         |
             +-----------+-----------+
             |                       |
             v                       v
       Business Logic          Shared Security
                                     |
                                     v
                              URL Validation
                                     |
                                     v
                              Outbound HTTP
                         |
                         v
                    Repository
                         |
                         v
                     Database

Any exception
      |
      v
GlobalExceptionHandler
      |
      +--> Consistent HTTP response
      |
      +--> Internal diagnostic logging
```

The most important architectural idea is:

**Business modules implement product functionality, while cross-cutting components provide consistent security, validation, error handling, logging and infrastructure behavior across those modules.**

This separation keeps TraceNest maintainable as additional features are introduced.

---

**End of Document 10 — Cross-Cutting Engineering, Error Handling and Logging**
