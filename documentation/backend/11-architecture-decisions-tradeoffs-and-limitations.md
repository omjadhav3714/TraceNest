
# TraceNest Backend — Document 11
# Architecture Decisions, Trade-offs and Technical Limitations

**Technology Stack:** Java 17, Spring Boot 4.2.0, PostgreSQL, Spring Data JPA, Spring Security, Flyway, Apache HttpClient 5

---

# 1. Purpose of This Document

This document explains the architectural decisions behind TraceNest.

Previous documents explained individual modules and their implementation.

This document answers a different set of questions:

- Why did we choose Spring Boot?
- Why Java 17?
- Why PostgreSQL instead of MongoDB?
- Why a modular monolith instead of microservices?
- Why JWT authentication?
- Why Flyway instead of automatic schema updates?
- Why use JPA and repository abstractions?
- Why use UUID primary keys?
- Why implement SSRF protection?
- Why use an in-memory rate limiter?
- What limitations exist in the current implementation?
- What would we improve before operating at a larger scale?

The goal is to understand the reasoning behind the architecture rather than simply memorizing the technology names.

---

# 2. Product Architecture and Requirements

TraceNest is an API monitoring, webhook debugging and API testing platform.

Its main capabilities are:

1. API Health Monitoring.
2. Webhook Inspector and Replay.
3. API Testing Client.
4. Saved Requests and Collections.
5. Environment Management.
6. Incident Management.
7. In-App Notifications.
8. Dashboard and Analytics.
9. CSV Reporting.

The backend needs to support:

- User authentication.
- Multiple users with isolated data.
- Scheduled monitoring.
- Outbound HTTP requests.
- Webhook ingestion from external services.
- Historical monitoring records.
- Incident lifecycle management.
- Analytics queries.
- Secure handling of user-provided URLs.
- Predictable database schema changes.

The architecture was selected around these requirements.

---

# 3. Architectural Style: Modular Monolith

<badge color="success">Current architecture</badge>

TraceNest uses a modular monolithic architecture.

This means the application is deployed as one Spring Boot application, but its code is separated into logical modules and packages.

Conceptually:

```text
                  TraceNest Backend
                         |
                Spring Boot Application
                         |
       +-----------------+-----------------+
       |                 |                 |
       v                 v                 v
 Authentication      Monitoring        Webhooks
       |                 |                 |
       v                 v                 v
   Auth Module      Monitor Module    Webhook Module
       |                 |                 |
       +-----------------+-----------------+
                         |
       +-----------------+-----------------+
       |                 |                 |
       v                 v                 v
  API Testing        Incidents         Analytics
       |                 |                 |
       +-----------------+-----------------+
                         |
                         v
                     PostgreSQL
```

All modules run inside the same application process.

They communicate through Java method calls, Spring dependency injection and shared persistence infrastructure.

## 3.1 Why a Modular Monolith?

TraceNest is a portfolio product being developed by one developer.

At the current stage, separate services would introduce infrastructure and operational complexity without providing enough benefit.

A modular monolith provides:

- One application to build.
- One application to run.
- One deployment unit.
- Straightforward local debugging.
- Simple transactions where needed.
- Shared security configuration.
- Lower infrastructure requirements.
- Clear module boundaries through packages.

It allows the application to grow without immediately introducing distributed-system complexity.

## 3.2 Why Not Microservices?

A microservices architecture would split the application into independently deployed services.

For example:

```text
Authentication Service
Monitoring Service
Webhook Service
Analytics Service
Notification Service
```

Each service could have its own deployment lifecycle and potentially its own database.

However, this introduces additional responsibilities:

- Service-to-service communication.
- Network failure handling.
- Distributed authentication.
- Service discovery.
- API versioning between services.
- Distributed tracing.
- Deployment orchestration.
- Inter-service authorization.
- Data consistency.
- More infrastructure and operational costs.

For the current TraceNest workload, these costs are not justified.

## 3.3 When Would Microservices Make Sense?

Microservices could become useful if:

- Monitoring requires independent horizontal scaling.
- Webhook ingestion has a very different scaling profile.
- Analytics becomes computationally expensive.
- Teams need independent deployment ownership.
- Different modules require different infrastructure.
- Module failures need stronger isolation.

The architecture should evolve because of actual scaling or organizational requirements, not simply because microservices are popular.

---

# 4. Technology Decision: Java 17

TraceNest uses Java 17.

## 4.1 Why Java?

Java provides:

- Strong static typing.
- Mature object-oriented programming support.
- Extensive backend ecosystem.
- Reliable concurrency primitives.
- Mature database integration.
- Mature HTTP client libraries.
- Strong tooling and debugging support.

Java is particularly suitable for applications involving business logic, database access, background processing and security.

## 4.2 Why Java 17?

Java 17 is an LTS release.

LTS means Long-Term Support.

It provides a stable foundation for a backend project.

Java 17 also supports modern language features such as:

- Records.
- Pattern matching for `instanceof`.
- Text blocks.
- Sealed classes.
- Improved switch expressions.

It offers a modern development experience without requiring the application to use the newest Java release.

## 4.3 Why Not Node.js?

Node.js is a valid backend technology.

It is particularly useful for asynchronous I/O-heavy applications.

However, TraceNest was designed around Java and Spring Boot.

Java provides a strong ecosystem for:

- Enterprise backend development.
- Structured business logic.
- Spring Security.
- Spring Data JPA.
- Scheduled processing.
- Transaction management.

The decision is not that Node.js is inferior.

The decision is based on the project's chosen ecosystem and implementation requirements.

---

# 5. Technology Decision: Spring Boot

TraceNest uses Spring Boot 4.2.0.

## 5.1 Why Spring Boot?

Spring Boot simplifies the development of production-style Java applications.

It provides:

- Dependency injection.
- Auto-configuration.
- REST API development.
- Security integration.
- Database integration.
- Validation.
- Scheduling.
- Exception handling.
- Configuration management.

Instead of manually wiring every infrastructure component, Spring manages much of the application lifecycle.

## 5.2 Why Not Build Everything Using Plain Java?

A plain Java application would require more manual infrastructure work.

For example, we would need to manage:

- HTTP routing.
- Request parsing.
- Dependency construction.
- Security integration.
- Database connection management.
- Transaction handling.
- Application configuration.

Spring Boot provides these capabilities through an established framework.

This allows more development time to be spent on TraceNest's actual product functionality.

## 5.3 Why Not Use a Different Java Framework?

Frameworks such as Quarkus and Micronaut are also valid choices.

They offer different advantages, including startup performance and resource efficiency.

Spring Boot was selected because of its mature ecosystem, extensive documentation, broad industry usage and integration with the libraries used in TraceNest.

---

# 6. Technology Decision: PostgreSQL

<badge color="success">Current database</badge>

TraceNest uses PostgreSQL as its relational database.

## 6.1 Why PostgreSQL?

TraceNest has several related data models:

```text
User
 |
 +-- API Monitors
 |       |
 |       +-- Monitoring Results
 |       |
 |       +-- Incidents
 |
 +-- Webhook Endpoints
 |       |
 |       +-- Webhook Events
 |               |
 |               +-- Webhook Replays
 |
 +-- API Collections
 |       |
 |       +-- Saved Requests
 |
 +-- API Environments
 |
 +-- Notifications
```

These relationships are naturally represented using relational tables and foreign keys.

PostgreSQL provides:

- ACID transactions.
- Foreign key constraints.
- Indexes.
- Aggregate queries.
- Joins.
- Strong SQL support.
- UUID support.
- Date and timestamp functions.
- JSON-related capabilities.

It is a good fit for TraceNest's relational data model.

## 6.2 Why Not MongoDB?

MongoDB is a document database.

It can be useful when the main data model consists of flexible documents with fewer relational requirements.

TraceNest has important relationships between users, monitors, incidents, events and other records.

Using PostgreSQL makes these relationships explicit.

It also supports analytics queries using SQL aggregation.

MongoDB could still be used for a future specialized workload, but replacing PostgreSQL is not justified by the current requirements.

## 6.3 Why Not MySQL?

MySQL is also a valid relational database.

PostgreSQL was selected because of its SQL capabilities, strong aggregation support, UUID support and useful date/time functions.

The decision is not that MySQL cannot implement TraceNest.

Both databases could support the current relational model.

---

# 7. Database Design Decisions

## 7.1 UUID Primary Keys

TraceNest uses UUID primary keys for its entities.

A UUID is a globally unique identifier.

Example:

```text
550e8400-e29b-41d4-a716-446655440000
```

### Why UUID?

UUIDs offer:

- Globally unique identifiers.
- Less predictable public identifiers than sequential integers.
- Easier identifier generation across independent components.
- Convenient data integration if services are separated in the future.

### Why Not Auto-Increment IDs?

Sequential numeric IDs are simple and efficient.

However, they are easier to enumerate when exposed through public APIs.

UUIDs make direct enumeration less obvious.

Important: UUIDs are not an authorization mechanism. Every resource must still be checked against the authenticated user's ownership.

## 7.2 Relational Mapping

TraceNest uses JPA entity relationships.

For example:

- Monitoring results belong to monitors.
- Incidents belong to monitors.
- Webhook events belong to webhook endpoints.
- Replays belong to webhook events.
- Notifications can reference incidents.
- Users own their resources.

This makes relationships explicit in the object model.

## 7.3 Why Use Foreign Keys?

Foreign keys help maintain referential integrity.

For example, a monitoring result should refer to an existing monitor.

Without referential integrity, the database could contain orphaned records.

Foreign keys make invalid relationships harder to create.

## 7.4 Why Store Some JSON as TEXT?

Some request-related and webhook-related information is stored as text.

Examples include:

- Headers.
- Request bodies.
- JSON-like request configuration.

This provides flexibility when the application needs to preserve user-supplied payloads.

However, TEXT does not provide the same JSON validation and querying capabilities as PostgreSQL JSONB.

A future migration to JSONB could be useful if the application needs to query nested JSON fields or enforce JSON structure at the database level.

---

# 8. ORM Decision: Spring Data JPA

TraceNest uses Spring Data JPA.

## 8.1 Why JPA?

JPA maps Java objects to relational database tables.

It reduces repetitive database access code.

For example:

```java
public interface ApiMonitorRepository
        extends JpaRepository<ApiMonitor, UUID> {
}
```

This provides common operations such as:

- Save.
- Find by ID.
- Delete.
- Find all.
- Count.

Custom queries can be added when the business requirements need them.

## 8.2 Why Not Write Every Query Using JDBC?

JDBC provides direct SQL access.

It is useful when exact SQL control is required.

However, writing every CRUD operation manually would add repetitive mapping and query code.

JPA is convenient for entity-oriented business operations.

TraceNest can still use native SQL or projections for aggregate queries where database-specific behavior is useful.

## 8.3 Why Use Projections?

Dashboard and analytics queries often need aggregate values rather than full entity objects.

Projections allow repositories to return only the fields required by the service.

This avoids loading unnecessary entity data.

---

# 9. Database Migration Decision: Flyway

TraceNest uses Flyway for schema versioning.

Hibernate is configured with:

```properties
spring.jpa.hibernate.ddl-auto=validate
```

## 9.1 Why Flyway?

Flyway provides version-controlled SQL migrations.

For example:

```text
V1__initial_schema.sql
V2__add_monitor_column.sql
V3__add_notification_index.sql
```

Each migration represents a database change.

This gives the team a clear history of schema evolution.

## 9.2 Why Not ddl-auto=update?

Hibernate's update mode attempts to adjust the database schema automatically based on entity mappings.

This can be convenient during experimentation.

However, automatic schema changes are less explicit and can be difficult to review in a controlled deployment workflow.

Flyway makes schema changes deliberate and versioned.

## 9.3 Why Use validate?

The responsibilities are separated:

```text
Flyway
  |
  v
Applies schema migrations

Hibernate validate
  |
  v
Checks entity/schema compatibility
```

Hibernate validates mappings without becoming the schema migration mechanism.

## 9.4 Why Not Use Liquibase?

Liquibase is another mature migration tool.

It supports several migration formats and advanced change-management features.

Flyway was selected because versioned SQL migrations meet TraceNest's requirements and keep the migration process straightforward.

---

# 10. Authentication Decision: JWT

TraceNest uses JWT-based authentication.

## 10.1 Why JWT?

TraceNest exposes REST APIs that can be consumed by different clients.

A client sends a bearer token with each protected request.

This avoids relying on a traditional server-side HTTP session.

JWT authentication is useful for:

- Web clients.
- Mobile applications.
- Stateless REST APIs.
- Independent API requests.

## 10.2 Why Not Session-Based Authentication?

Traditional session authentication stores session state on the server or in a shared session store.

This is a valid approach, particularly for server-rendered web applications.

JWT was selected because TraceNest is designed as an API backend for separate clients.

## 10.3 JWT Is Not Authorization by Itself

A valid token proves that the request has an authenticated identity.

It does not automatically prove that the user owns a requested resource.

TraceNest performs owner-scoped database queries.

Conceptually:

```text
JWT
 |
 v
Authenticated User UUID
 |
 v
Owner-Scoped Repository Query
 |
 v
User's Own Resource
```

This is an important distinction.

Authentication answers:

"Who is making the request?"

Authorization answers:

"Is this user allowed to access this resource?"

Both are necessary.

---

# 11. Password Security Decision: BCrypt

TraceNest uses:

```java
new BCryptPasswordEncoder(12)
```

BCrypt hashes passwords using a configurable work factor.

It is designed to make password verification computationally expensive.

Why not use a fast general-purpose hash such as SHA-256 directly?

Fast hashes are not ideal for password storage because attackers can test many guesses quickly.

A password-specific hashing algorithm such as BCrypt is designed to make guessing more expensive.

The original password is never stored as plaintext.

---

# 12. Owner-Scoped Data Access

One of the most important architectural decisions in TraceNest is owner-scoped data access.

Every user's private resources must remain isolated.

Examples include:

- Monitors.
- Monitoring results.
- Incidents.
- Webhook endpoints.
- Webhook events.
- Saved requests.
- Collections.
- Environments.
- Notifications.
- Analytics.

The owner identity is obtained from the authenticated security context.

The backend does not trust a client-supplied owner ID.

Conceptually:

```text
Authenticated Request
        |
        v
Current User UUID
        |
        v
Service Layer
        |
        v
Repository Query
        |
        v
WHERE resource_id = ?
AND owner_id = ?
```

## 12.1 Why Is This Important?

Suppose User A submits:

```http
GET /api/monitors/{user-b-monitor-id}
```

The backend must not return User B's monitor simply because the UUID exists.

The repository query must include the authenticated owner.

## 12.2 Why Not Rely Only on UUIDs?

UUIDs make identifiers difficult to guess, but they do not prevent unauthorized access.

An attacker could still obtain another resource's UUID from logs, shared links or other sources.

Authorization must be enforced by the backend.

---

# 13. Scheduled Monitoring Decision

TraceNest uses Spring's scheduling support.

The monitoring engine periodically checks monitors that are due.

The scheduler uses a fixed delay of 10 seconds.

The engine determines which monitors are due based on their configured monitoring intervals.

## 13.1 Why Scheduled Processing?

API monitoring is a background activity.

It should continue without requiring a user to open the dashboard or manually request a health check.

A scheduled task provides a simple mechanism for periodic execution.

## 13.2 Why Not Use a Separate Worker Service?

A separate worker service could independently execute monitoring tasks.

However, it would introduce:

- Another application process.
- Deployment configuration.
- Communication or shared-state requirements.
- Additional operational complexity.

For the current workload, Spring scheduling inside the backend is sufficient.

## 13.3 Future Scaling

If monitoring volume increases substantially, the application could move toward:

- Dedicated monitoring workers.
- A distributed task queue.
- Partitioned monitoring workloads.
- Centralized scheduling.
- Multiple worker instances.

The current scheduler should not be assumed to provide distributed scheduling or guaranteed exactly-once execution.

---

# 14. Outbound HTTP Client Decision

TraceNest performs outbound HTTP requests for monitoring and API testing.

The shared outbound client uses Apache HttpClient 5.

## 14.1 Why Apache HttpClient?

It provides:

- Connection pooling.
- Configurable timeouts.
- Custom DNS resolution.
- Redirect controls.
- Retry controls.
- Connection lifecycle management.

These features are useful for a backend that makes repeated outbound HTTP requests.

## 14.2 Why Not Use a New Client for Every Request?

Creating a new client for each operation would repeatedly create connection-management infrastructure.

A shared configured client allows connection reuse and consistent settings.

## 14.3 Why Disable Redirects?

Redirects could send a request to a destination that was not directly validated.

Disabling automatic redirects prevents the HTTP client from silently following that destination.

## 14.4 Why Disable Retries?

Automatic retries could repeat requests and create side effects.

TraceNest favors predictable outbound request behavior.

## 14.5 Why Does Webhook Replay Use a Different Client?

Webhook replay currently uses Java's built-in HTTP client.

It has its own timeout and redirect configuration.

This is an implementation difference and a known consistency limitation.

A future improvement would be to unify outbound HTTP behavior behind a common abstraction.

---

# 15. Security Decision: SSRF Protection

TraceNest accepts URLs from users and makes outbound requests.

This creates an SSRF risk.

A malicious user could attempt to access:

- Localhost.
- Private network addresses.
- Link-local addresses.
- Internal hostnames.
- Cloud metadata endpoints.

TraceNest uses:

```text
UrlSafetyValidator
ValidatedDnsResolver
```

The validation checks:

- URL protocol.
- Hostname.
- User information.
- Fragments.
- Port.
- Resolved IP addresses.
- IPv4 special-use ranges.
- IPv6 address ranges.

The custom DNS resolver uses the validated DNS results for outbound Apache HTTP requests.

## 15.1 Why Is This Necessary?

A URL being syntactically valid does not mean it is safe for the backend to access.

For example:

```text
http://127.0.0.1:8080
```

is a valid HTTP URL but could target an internal service.

The application must validate the destination, not just the URL syntax.

## 15.2 Why Is Application Validation Not Enough?

Application-level validation reduces risk but does not replace network controls.

A production environment should also restrict outbound traffic using infrastructure controls.

Examples:

- Firewall policies.
- Container network restrictions.
- Cloud network rules.
- Egress filtering.

This creates defense in depth.

---

# 16. Rate Limiting Decision

TraceNest uses an in-memory rate limiter for login and registration.

Current rule:

```text
5 requests per 60 seconds
```

The key combines remote IP and request path.

The implementation uses ConcurrentHashMap.

## 16.1 Why In-Memory Rate Limiting?

It is simple to implement and sufficient for a single application instance.

It does not require another infrastructure dependency.

## 16.2 Why Not Redis?

Redis could provide shared rate-limit state across multiple application instances.

However, it would add another service to operate and configure.

The current application does not require distributed rate limiting.

## 16.3 What Is the Trade-off?

The in-memory implementation:

- Resets on restart.
- Is local to one application instance.
- Does not synchronize across multiple instances.

A distributed deployment should use shared state or gateway-level rate limiting.

---

# 17. Webhook Ingestion Decision

TraceNest exposes public webhook receiver endpoints.

External systems send requests to a unique endpoint token.

The backend uses the token to identify the webhook endpoint.

The raw token is returned during endpoint creation, while its SHA-256 hash is stored.

## 17.1 Why Not Require JWT for Webhook Receivers?

External services sending webhooks generally do not have a TraceNest user JWT.

A dedicated endpoint token provides a way to identify the receiving endpoint without requiring an interactive user login.

The management APIs remain protected by JWT.

The receiver is public at the Spring Security layer but still validates the endpoint token.

## 17.2 Why Store a Token Hash?

Storing a hash instead of the raw token reduces exposure if the database is accessed.

The application can hash the incoming token and look up the matching stored hash.

The raw token is only needed by the external sender.

## 17.3 Current Limitations

The receiver is not a complete enterprise webhook delivery platform.

Potential future improvements include:

- Payload-size enforcement.
- Sensitive payload redaction.
- Retention policies.
- Token rotation.
- Better proxy-aware source IP handling.
- Asynchronous ingestion.
- Delivery guarantees.
- Signature verification for supported providers.

---

# 18. Incident Management Decision

TraceNest creates incidents based on monitoring results.

The lifecycle is:

```text
Monitoring Result
       |
       +---- DOWN ----> Open Incident
       |                    |
       |                    v
       |              Active Incident
       |                    |
       |                    v
       |              Further DOWN
       |              Updates Incident
       |
       +---- UP ------> Resolve Active Incident
```

The application avoids creating a new incident for every repeated DOWN result while an active incident already exists.

## 18.1 Why Create Incidents?

A monitoring result represents an individual check.

An incident represents an operational failure period.

For example, ten consecutive failed checks should generally be represented as one ongoing incident rather than ten unrelated incidents.

## 18.2 Current Limitation: Concurrent Creation

The application checks for an active incident before creating a new one.

However, application-level checking alone does not fully protect against concurrent creation races.

Two workers could theoretically check at the same time and both attempt to create an incident.

A future improvement could use:

- Database-level uniqueness enforcement.
- Transactional locking.
- A stronger concurrency-control strategy.

This is an important distinction between normal single-process behavior and concurrency guarantees.

---

# 19. Analytics and Reporting Decision

TraceNest uses PostgreSQL aggregate queries and projections.

The analytics service combines data from monitoring, incidents and webhook events.

It supports rolling ranges:

```text
24h
7d
30d
```

CSV reports are generated by the backend.

## 19.1 Why Database Aggregation?

The database can efficiently perform:

- COUNT.
- AVG.
- SUM.
- GROUP BY.
- Date filtering.
- Date truncation.

This avoids loading every historical record into Java.

## 19.2 Why Not a Separate Analytics Database?

A separate analytics database would add synchronization and infrastructure requirements.

The current workload can be handled by PostgreSQL.

If analytics queries become expensive, possible improvements include:

- Materialized views.
- Summary tables.
- Background aggregation.
- Caching.
- A dedicated analytics data store.

These should be introduced based on measured requirements.

## 19.3 Why CSV?

CSV is simple and widely supported.

It can be opened using spreadsheet applications or processed with programming tools.

It meets the initial export requirements without requiring a separate spreadsheet-generation system.

---

# 20. Infrastructure and Cost Decisions

TraceNest was designed with a strong preference for minimizing recurring infrastructure costs.

This influenced several decisions.

## 20.1 Local-First Development

The backend is developed and tested locally.

PostgreSQL runs locally through Docker.

This allows the core application to be developed without requiring a permanently running cloud database.

## 20.2 Why Not Depend on Paid Managed Services?

Managed services can reduce operational work, but they can introduce recurring costs.

The initial goal is to build and validate the product while keeping infrastructure costs as low as possible.

This is why optional services such as paid push-notification infrastructure were not introduced.

## 20.3 Push Notifications Were Deferred

TraceNest currently provides in-app notifications.

Firebase Cloud Messaging was skipped because the current product direction prioritizes a no-cost infrastructure footprint.

This does not prevent adding push notifications later.

It simply keeps the current implementation focused on the core backend features.

## 20.4 Hosting Considerations

The backend is not being deployed as part of this documentation stage.

Dockerization and deployment are planned after the technical documentation is complete.

The eventual hosting choice must be evaluated against:

- Free-tier availability.
- Runtime limitations.
- Persistent storage.
- PostgreSQL availability.
- Network restrictions.
- Scheduled-task reliability.
- Resource limits.
- Operational maintenance.

A free tier should never be assumed to remain available permanently.

---

# 21. Important Database and Implementation Limitations

The following are observations from the current implementation and schema, not claims that the system is necessarily unusable.

## 21.1 Owner Nullability Mismatch

The `api_monitors.user_id` column in the initial migration permits NULL, while the entity mapping marks the owner as mandatory.

This is a schema/entity consistency issue worth correcting through a migration after confirming existing data.

Some other owner columns also permit NULL in the initial schema.

A future schema-hardening migration should align database constraints with the intended ownership model.

## 21.2 Environment Reference in API Executions

`ApiRequestExecution.environmentId` is stored as a UUID rather than a JPA entity relationship.

The database does not currently enforce a foreign key from that field to `api_environments`.

This simplifies the execution record but means referential integrity is not enforced by that relationship.

A future design could add a foreign key or store an explicit environment snapshot.

## 21.3 No Database Constraint for One Active Incident

The incident lifecycle relies on application-level checks.

There is no database-level uniqueness constraint guaranteeing one active incident per monitor.

A concurrency-safe design should be considered before running multiple monitoring workers.

## 21.4 No Cascade Delete Policy

The schema does not use broad foreign-key `ON DELETE CASCADE` behavior.

This avoids automatic deletion of related data but means deletion workflows need to be handled deliberately.

A future deletion policy should specify which records are:

- Deleted.
- Retained for audit purposes.
- Archived.
- Anonymized.

## 21.5 TEXT Instead of JSONB

Some JSON-like content is stored in TEXT columns.

This preserves content but does not provide PostgreSQL JSONB validation and indexing.

JSONB could be considered for fields that need structured querying.

## 21.6 Timestamp Without Time Zone

The database uses timestamp columns without time zone, while the application uses LocalDateTime.

This requires a consistent timezone convention.

A future implementation should define UTC storage and explicit conversion rules.

## 21.7 Index Coverage

The initial migration includes several explicit indexes for frequently queried relationships and timestamps.

However, not every owner-related column has a dedicated secondary index.

Additional indexes should be introduced based on actual query patterns and execution plans.

Indexes improve reads but also add storage and write overhead.

## 21.8 Webhook Analytics Gaps

Hourly webhook aggregation groups hours containing events.

Hours without events are not automatically returned by the raw aggregate query.

A calendar/hour series can be generated and merged with query results if a continuous chart is required.

## 21.9 Webhook Replay Client Difference

Webhook replay uses Java HttpClient rather than the shared Apache client.

This creates separate HTTP configuration and security maintenance responsibilities.

Unifying outbound HTTP behavior is a possible improvement.

---

# 22. Current Architecture vs Future Architecture

It is important to distinguish implemented features from planned improvements.

| Area | Current implementation | Possible future improvement |
|---|---|---|
| Architecture | Modular monolith | Separate services only if justified |
| Database | PostgreSQL | Read replicas or separate analytics store |
| Persistence | Spring Data JPA | Specialized SQL where needed |
| Schema changes | Flyway | Continued versioned migrations |
| Authentication | JWT | Token revocation/rotation strategy |
| Password storage | BCrypt | Reassess work factor over time |
| Rate limiting | In-memory | Shared distributed rate limiter |
| Monitoring | Spring scheduler | Dedicated worker queue |
| Outbound HTTP | Apache client for monitoring/testing | Common client abstraction for all outbound operations |
| Webhook replay | Java HttpClient | Unified outbound HTTP policy |
| Analytics | PostgreSQL aggregation | Materialized views or background aggregation |
| Reporting | Synchronous CSV generation | Asynchronous export for large reports |
| Notifications | In-app | Optional push notifications |
| SSRF | Application URL/DNS validation | Network-level egress controls |
| Deployment | Local development | Dockerized deployment |

---

# 23. What Would I Improve Before Production?

If TraceNest were being prepared for a larger production workload, I would prioritize improvements in the following order.

## Priority 1 — Security Hardening

- Review all owner-scoped repository queries.
- Add network-level egress restrictions.
- Review webhook replay outbound security.
- Establish secret rotation.
- Review token lifecycle and revocation requirements.
- Ensure logs never expose credentials or sensitive payloads.

## Priority 2 — Database Integrity

- Align nullable database columns with entity constraints.
- Review missing foreign keys.
- Define deletion and retention policies.
- Add concurrency-safe active incident enforcement.
- Review indexes using actual query plans.

## Priority 3 — Operational Reliability

- Add centralized log collection.
- Add application health and readiness checks.
- Monitor database connection-pool usage.
- Monitor scheduler execution delays.
- Define backup and restore procedures.
- Define recovery procedures.

## Priority 4 — Scalability

- Measure monitoring throughput.
- Introduce worker separation only if needed.
- Consider distributed scheduling if multiple workers are deployed.
- Add distributed rate limiting.
- Optimize expensive analytics queries.
- Consider asynchronous report generation.

## Priority 5 — User Experience

- Add richer latency percentiles.
- Add better incident analytics.
- Add notification preferences.
- Add retention controls.
- Improve webhook event search and filtering.

These priorities are based on operational risk and expected value, not simply technology trends.

---

# 24. Architecture Decision Summary

The key decisions can be summarized as follows.

| Decision | Selected approach | Main reason |
|---|---|---|
| Architecture | Modular monolith | Simpler development and deployment |
| Language | Java 17 | Stable LTS and mature backend ecosystem |
| Framework | Spring Boot | Dependency injection and backend infrastructure |
| Database | PostgreSQL | Relational data and aggregation |
| ORM | Spring Data JPA | Entity persistence and repository abstraction |
| Primary keys | UUID | Globally unique identifiers |
| Migrations | Flyway | Version-controlled schema changes |
| ORM schema mode | Validate | Avoid automatic schema mutation |
| Authentication | JWT | Stateless REST API authentication |
| Password hashing | BCrypt | Password-specific hashing |
| Authorization | Owner-scoped queries | User data isolation |
| Scheduler | Spring scheduling | Simple periodic monitoring |
| HTTP client | Apache HttpClient 5 | Pooling and outbound configuration |
| SSRF defense | URL validation and DNS resolver | Reduce unsafe outbound requests |
| Rate limiting | In-memory filter | Simple single-instance protection |
| Analytics | PostgreSQL projections | Efficient aggregate queries |
| Reporting | CSV | Portable and simple export |
| Notifications | In-app | Avoid extra infrastructure dependency |

---

# 25. Interview-Ready Architecture Questions

## Q1. Why did you choose a modular monolith instead of microservices?

**Answer:**

TraceNest is currently developed and maintained by one developer. A modular monolith provides clear package-level separation while keeping deployment and infrastructure simple. Microservices would introduce service discovery, network communication, distributed authentication and deployment complexity. I would consider splitting modules only when independent scaling or operational requirements justify it.

## Q2. How would you scale the monitoring engine?

**Answer:**

I would first measure scheduler execution time, monitor volume and outbound request concurrency. If the current scheduler becomes a bottleneck, I would separate monitoring execution into dedicated workers. A distributed queue could distribute due monitoring jobs, and worker instances could scale independently. I would also introduce concurrency controls to prevent duplicate execution.

## Q3. Why PostgreSQL instead of MongoDB?

**Answer:**

TraceNest has relational entities such as users, monitors, monitoring results, incidents, webhook endpoints and events. PostgreSQL provides foreign keys, transactions and powerful aggregate queries. MongoDB is useful for document-oriented workloads, but PostgreSQL fits the current data relationships and reporting requirements better.

## Q4. Why use Flyway with Hibernate validate?

**Answer:**

Flyway manages explicit, versioned database migrations. Hibernate validate checks whether the entity mappings match the database schema. This separates schema evolution from ORM validation and avoids relying on automatic schema updates in deployment environments.

## Q5. How do you prevent one user from accessing another user's data?

**Answer:**

The authenticated user identity is obtained from the JWT security context. Repository queries include the owner UUID when retrieving private resources. We do not trust a client-supplied owner ID. UUIDs make identifiers less predictable, but actual authorization is enforced through owner-scoped data access.

## Q6. What happens if two monitoring workers create an incident simultaneously?

**Answer:**

The current implementation checks for an existing active incident before creating one. However, that application-level check does not fully eliminate concurrent creation races. Before running multiple workers, I would add database-level concurrency protection, such as a suitable uniqueness constraint or transactional locking.

## Q7. How do you protect outbound HTTP requests?

**Answer:**

TraceNest validates submitted URLs, restricts protocols and ports, checks hostnames and resolved IP addresses, and uses a custom DNS resolver for the shared Apache HTTP client. Automatic redirects and retries are disabled. For production, I would also enforce network-level egress restrictions.

## Q8. Why is your rate limiter not Redis-based?

**Answer:**

The current backend is a single-instance application and the in-memory rate limiter is sufficient for the initial requirements. Redis would add another infrastructure dependency. If the application scales horizontally, I would move rate-limit state to shared storage or enforce limits at an API gateway.

## Q9. What is the biggest architectural limitation today?

**Answer:**

The application is designed for a relatively small deployment. Some protections and background-processing mechanisms are single-instance oriented. Before scaling horizontally, I would focus on distributed rate limiting, scheduler coordination, incident concurrency protection and consistent outbound HTTP security.

## Q10. How would you handle increasing database size?

**Answer:**

I would first inspect query plans and database growth. I would introduce appropriate indexes, retention policies and archival strategies. For expensive analytics, I could use summary tables or materialized views. I would avoid introducing a separate analytics database until the measured workload justified it.

## Q11. Why not use Kafka or RabbitMQ?

**Answer:**

The current modules can communicate within the same Spring Boot application, so a message broker is not necessary for the initial implementation. A broker could become useful if monitoring jobs, webhook ingestion or notification delivery needed independent asynchronous processing and scaling.

## Q12. What would justify moving from a monolith to microservices?

**Answer:**

Independent scaling requirements, separate team ownership, different deployment lifecycles, resource isolation or operational bottlenecks could justify it. I would use measured evidence rather than splitting services only to follow an architectural trend.

## Q13. Is JWT enough to secure an API?

**Answer:**

No. JWT provides authentication, but authorization must still be enforced. TraceNest uses owner-scoped queries so an authenticated user can access only their own resources. Input validation, rate limiting, secure password hashing and outbound URL validation provide additional protections.

## Q14. What is the difference between application-level and infrastructure-level SSRF protection?

**Answer:**

Application-level protection validates URLs, hostnames and IP addresses before making outbound requests. Infrastructure-level protection restricts which network destinations the application can reach. Combining both provides defense in depth.

## Q15. Why did you avoid adding more infrastructure early?

**Answer:**

The initial objective was to build a working product with minimal recurring cost and operational complexity. I chose technologies that can run locally and support the required features. Additional infrastructure should be introduced when it solves a demonstrated requirement.

---

# 26. How to Explain TraceNest in an Interview

A concise architecture explanation:

"TraceNest is a modular monolithic backend built using Java 17 and Spring Boot. It uses PostgreSQL for relational persistence and Spring Data JPA for database access. Flyway manages schema migrations, while Hibernate validates entity mappings.

The platform provides API health monitoring, webhook inspection and replay, an API testing client, incident management, notifications and analytics.

Authentication is JWT-based, with BCrypt password hashing and owner-scoped repository queries for user data isolation.

For outbound HTTP operations, the monitoring and API testing modules use a shared Apache HttpClient configuration with connection pooling, timeouts and URL safety validation to reduce SSRF risk.

The monitoring engine runs scheduled checks and updates incident state. Analytics uses PostgreSQL aggregate queries and projections, and reporting supports CSV exports.

I chose a modular monolith because it keeps development and deployment manageable while preserving clear module boundaries. I would consider dedicated workers or microservices only when actual workload or scaling requirements justify the added complexity."

---

# 27. Final Architecture Mental Model

```text
                         CLIENTS
                            |
                            v
                    SPRING BOOT API
                            |
          +-----------------+-----------------+
          |                 |                 |
          v                 v                 v
     Authentication     Monitoring        Webhooks
          |                 |                 |
          |                 v                 |
          |          Scheduled Engine         |
          |                 |                 |
          +-----------------+-----------------+
                            |
          +-----------------+-----------------+
          |                 |                 |
          v                 v                 v
      API Testing        Incidents         Analytics
          |                 |                 |
          +-----------------+-----------------+
                            |
                            v
                       PostgreSQL
                            |
                            v
                       Flyway Schema

Shared Infrastructure:
- Spring Security
- JWT
- BCrypt
- Validation
- Global Exception Handling
- Logging
- URL Safety Validation
- Outbound HTTP Client
- Rate Limiting
- OpenAPI
```

The central architectural principle is:

**Keep the system simple enough to operate today, but structured enough to evolve tomorrow.**

TraceNest uses a modular monolith because it meets the current requirements without unnecessary distributed-system complexity. Its modules have clear responsibilities, shared infrastructure is centralized, and future improvements can be introduced when actual operational needs justify them.

---

**End of Document 11 — Architecture Decisions, Trade-offs and Technical Limitations**
