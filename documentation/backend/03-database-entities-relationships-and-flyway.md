# TraceNest Backend — Database Entities, Relationships and Flyway

> Source baseline: uploaded `backend.zip`  
> Entity package: `com.tracenest.backend.entity`  
> Repository package: `com.tracenest.backend.repository`  
> Migration: `src/main/resources/db/migration/V1__initial_schema.sql`  
> Database: PostgreSQL 17 (the migration dump header records PostgreSQL 17.12)

## 1. Why the database design matters

TraceNest stores several categories of information:

- user identity and ownership;
- API monitor definitions and historical check results;
- incidents and user notifications;
- webhook receiver endpoints, received events and replay attempts;
- saved API requests, collections, execution history and environments.

The database is relational because these records have clear relationships and ownership boundaries. PostgreSQL stores the persistent records; JPA entities map Java objects to tables; Spring Data repositories provide database access; Flyway records and applies schema migrations.

This chapter documents the actual entities, columns, relationships, constraints, indexes, and repository query patterns found in the uploaded source.

## 2. Database at a glance

The migration creates 12 application tables:

| Table | Entity | Purpose |
|---|---|---|
| `user_accounts` | `UserAccount` | User identity, password hash and role |
| `api_monitors` | `ApiMonitor` | Monitored API definitions and current status |
| `monitoring_results` | `MonitoringResult` | Historical result of each monitoring check |
| `incidents` | `Incident` | Incident lifecycle associated with a monitor |
| `user_notifications` | `UserNotification` | In-app notifications for a recipient |
| `webhook_endpoints` | `WebhookEndpoint` | User-owned webhook receiver endpoint metadata |
| `webhook_events` | `WebhookEvent` | Incoming webhook request details |
| `webhook_replays` | `WebhookReplay` | Attempt to forward/replay a received event |
| `api_request_collections` | `ApiRequestCollection` | User-owned grouping of saved API requests |
| `api_saved_requests` | `ApiSavedRequest` | Saved request definition |
| `api_request_executions` | `ApiRequestExecution` | Historical execution result of a saved request |
| `api_environments` | `ApiEnvironment` | Named set of environment variables |

`flyway_schema_history` is an additional Flyway-managed metadata table. It is not one of the 12 JPA application entities.

## 3. Primary keys and identifier strategy

Each of the 12 entities uses a UUID primary key:

```java
@Id
@GeneratedValue(strategy = GenerationType.UUID)
private UUID id;
```

The migration represents these IDs as PostgreSQL `uuid` columns.

### Why UUIDs?

UUIDs provide identifiers that can be generated without relying on a single sequential database counter. They are convenient for API resources and distributed generation patterns.

Trade-offs:

- UUIDs are larger than 32-bit or 64-bit integer keys.
- Random UUID insertion can have different index locality characteristics from sequential IDs.
- UUIDs are not authorization tokens. Knowing a UUID must never replace owner checks.

The source uses UUID identifiers consistently across the entities.

## 4. Entity-by-entity documentation

## 4.1 `UserAccount` — `user_accounts`

**File:** `entity/UserAccount.java`

Purpose: stores a registered user account and the credential hash/role metadata.

| Field | Database column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Account identifier |
| `email` | `email` | varchar(255), not null, unique | Login email |
| `passwordHash` | `password_hash` | varchar(100), not null | Encoded password hash |
| `role` | `role` | varchar(20), not null; Java default `USER` | Account role |
| `createdAt` | `created_at` | timestamp, not null | Account creation time |

Entity details:

- `@Table` declares a unique constraint named `uk_user_accounts_email`.
- `@PrePersist` sets `createdAt` using `LocalDateTime.now()`.
- The entity stores `passwordHash`, not a raw password.
- The class does not declare inverse `@OneToMany` collections for the owned records; ownership is represented from the child entities.

**Why a unique email constraint?** The database enforces uniqueness even if two registration requests race. Application-level duplicate checks improve the response, but the database constraint is the final integrity guard.

## 4.2 `ApiMonitor` — `api_monitors`

**File:** `entity/ApiMonitor.java`

Purpose: stores the target endpoint and monitoring configuration/current state.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Monitor identifier |
| `name` | `name` | varchar(150), not null | Display name |
| `url` | `url` | varchar(2048), not null | Target URL |
| `method` | `method` | varchar(10), not null; Java default `GET` | HTTP method |
| `intervalSeconds` | `interval_seconds` | integer, not null; Java default `60` | Configured check interval |
| `status` | `status` | varchar(20), not null; Java default `UNKNOWN` | Current monitor status |
| `owner` | `user_id` | UUID foreign key | Owning account |
| `createdAt` | `created_at` | timestamp | Creation time |
| `updatedAt` | `updated_at` | timestamp | Last update time |

Entity details:

- `owner` is a `@ManyToOne(fetch = LAZY, optional = false)` relationship.
- `@JoinColumn(name = "user_id", nullable = false)` maps ownership.
- `@PrePersist` initializes both timestamps.
- `@PreUpdate` refreshes `updatedAt`.

The database migration defines the `user_id` foreign key, but its column declaration does not include `NOT NULL`. This differs from the entity's `nullable = false` mapping. Hibernate's `ddl-auto=validate` is not a complete substitute for reviewing database nullability constraints; this discrepancy should be reconciled in a future migration after checking existing data and deployment state.

## 4.3 `MonitoringResult` — `monitoring_results`

**File:** `entity/MonitoringResult.java`

Purpose: stores one historical result for a monitor check.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Result identifier |
| `monitor` | `monitor_id` | UUID foreign key, not null | Monitor that was checked |
| `status` | `status` | varchar(20), not null | Result status |
| `httpStatusCode` | `http_status_code` | integer, nullable | HTTP response code when available |
| `responseTimeMs` | `response_time_ms` | bigint, nullable | Measured response duration |
| `errorMessage` | `error_message` | varchar(1000), nullable | Failure/error detail |
| `checkedAt` | `checked_at` | timestamp, not null | Check timestamp |

Entity details:

- `monitor` is a required lazy `@ManyToOne`.
- `@PrePersist` sets `checkedAt`.
- Index `idx_monitor_checked_at` covers `(monitor_id, checked_at)`.

The index supports common access patterns that retrieve recent/history records for a monitor ordered or filtered by check time.

The result table preserves historical observations separately from `ApiMonitor.status`, which represents the monitor's current status.

## 4.4 `Incident` — `incidents`

**File:** `entity/Incident.java`

Purpose: represents an incident lifecycle associated with a monitor.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Incident identifier |
| `monitor` | `monitor_id` | UUID foreign key, not null | Related monitor |
| `status` | `status` | varchar(20), not null; default `OPEN` | Incident state |
| `severity` | `severity` | varchar(20), not null; default `HIGH` | Severity |
| `errorMessage` | `error_message` | varchar(1000) | Recorded error |
| `startedAt` | `started_at` | timestamp, not null | Incident start |
| `acknowledgedAt` | `acknowledged_at` | timestamp, nullable | Acknowledgement time |
| `resolvedAt` | `resolved_at` | timestamp, nullable | Resolution time |
| `createdAt` | `created_at` | timestamp, not null | Record creation time |
| `updatedAt` | `updated_at` | timestamp, not null | Last update time |

Entity details:

- Required lazy `@ManyToOne` to `ApiMonitor`.
- `@PrePersist` sets `startedAt`, `createdAt`, and `updatedAt` to the same current timestamp.
- `@PreUpdate` refreshes `updatedAt`.
- Indexes:
  - `idx_incidents_monitor_started` on `(monitor_id, started_at)`.
  - `idx_incidents_status` on `(status)`.

The schema does not define a uniqueness constraint that limits a monitor to one active incident. The application service/repository logic is responsible for finding/updating an active incident rather than creating duplicates in the normal workflow. A database-level concurrency guarantee is a separate design consideration.

## 4.5 `UserNotification` — `user_notifications`

**File:** `entity/UserNotification.java`

Purpose: stores in-app notifications for a user.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Notification identifier |
| `recipient` | `user_id` | UUID foreign key, not null | Notification owner |
| `incident` | `incident_id` | UUID foreign key, nullable | Related incident, if any |
| `type` | `type` | varchar(50), not null | Notification category |
| `title` | `title` | varchar(200), not null | Short heading |
| `message` | `message` | varchar(1000), not null | Notification text |
| `readAt` | `read_at` | timestamp, nullable | Null means unread in current model |
| `createdAt` | `created_at` | timestamp, not null | Creation time |

Entity details:

- Required lazy `@ManyToOne` to the recipient account.
- Optional lazy `@ManyToOne` to an incident.
- `@PrePersist` sets `createdAt`.
- Indexes:
  - `idx_notifications_user_created` on `(user_id, created_at)`.
  - `idx_notifications_user_read` on `(user_id, read_at)`.

The nullable `read_at` column supports an unread/read state without a separate boolean. A null value means no read timestamp has been recorded.

The notification table is a persistence mechanism for in-app notifications. It does not by itself imply push notification delivery.

## 4.6 `WebhookEndpoint` — `webhook_endpoints`

**File:** `entity/WebhookEndpoint.java`

Purpose: represents a named receiver endpoint that belongs to a user.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Endpoint record identifier |
| `owner` | `user_id` | UUID foreign key, nullable in migration | Owning account |
| `name` | `name` | varchar(150), not null | Endpoint display name |
| `tokenHash` | `token_hash` | varchar(64), not null, unique | Stored token hash |
| `active` | `active` | boolean, not null; Java default `true` | Whether endpoint is active |
| `createdAt` | `created_at` | timestamp, not null | Creation time |

Entity details:

- `owner` is a lazy `@ManyToOne`.
- `tokenHash` has a unique constraint in the entity mapping and migration.
- `@PrePersist` sets `createdAt`.

The token hash is stored rather than the raw receiver token. The raw token handling and lookup flow belong in the webhook/security module documentation.

The migration allows `user_id` to be null. The entity mapping also does not set `optional = false` or `nullable = false` for this relationship.

## 4.7 `WebhookEvent` — `webhook_events`

**File:** `entity/WebhookEvent.java`

Purpose: stores the captured details of an incoming webhook request.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Event identifier |
| `endpoint` | `endpoint_id` | UUID foreign key, not null | Receiver endpoint |
| `method` | `method` | varchar(10), not null | Incoming HTTP method |
| `headersJson` | `headers_json` | text | Captured headers as JSON text |
| `payload` | `payload` | text | Captured request body |
| `contentType` | `content_type` | varchar(255) | Incoming content type |
| `sourceIp` | `source_ip` | varchar(100) | Recorded source address |
| `receivedAt` | `received_at` | timestamp, not null | Event receive time |

Entity details:

- Required lazy `@ManyToOne` to `WebhookEndpoint`.
- `@PrePersist` sets `receivedAt`.
- Index `idx_webhook_event_received` covers `(endpoint_id, received_at)`.

The event table preserves request information for later inspection and replay. The body and headers are stored as text, with headers represented as JSON text by the application.

## 4.8 `WebhookReplay` — `webhook_replays`

**File:** `entity/WebhookReplay.java`

Purpose: stores an attempt to replay/forward a captured webhook event.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Replay record identifier |
| `event` | `event_id` | UUID foreign key, not null | Source webhook event |
| `destinationUrl` | `destination_url` | varchar(2048), not null | Replay target |
| `status` | `status` | varchar(20), not null | Replay outcome |
| `responseStatusCode` | `response_status_code` | integer | Destination HTTP status |
| `responseTimeMs` | `response_time_ms` | bigint | Replay duration |
| `errorMessage` | `error_message` | varchar(1000) | Failure information |
| `replayedAt` | `replayed_at` | timestamp, not null | Replay attempt time |

Entity details:

- Required lazy `@ManyToOne` to `WebhookEvent`.
- `@PrePersist` sets `replayedAt`.
- Index `idx_replay_event` covers `(event_id, replayed_at)`.

Each replay attempt is stored as its own row, so the source event can have a history of attempts.

## 4.9 `ApiRequestCollection` — `api_request_collections`

**File:** `entity/ApiRequestCollection.java`

Purpose: groups saved API requests under a named collection.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Collection identifier |
| `owner` | `user_id` | UUID foreign key, nullable in migration | Owning account |
| `name` | `name` | varchar(150), not null | Collection name |
| `description` | `description` | varchar(500) | Optional description |
| `createdAt` | `created_at` | timestamp, not null | Creation time |
| `updatedAt` | `updated_at` | timestamp, not null | Last update time |

Entity details:

- Lazy `@ManyToOne` to `UserAccount`.
- `createdAt` is `updatable = false`.
- `@PrePersist` initializes both timestamps.
- `@PreUpdate` refreshes `updatedAt`.

The collection does not declare a collection-side `@OneToMany` field. Saved requests hold the owning relationship through their `collection` field.

## 4.10 `ApiSavedRequest` — `api_saved_requests`

**File:** `entity/ApiSavedRequest.java`

Purpose: stores a reusable API request definition.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Saved request identifier |
| `owner` | `user_id` | UUID foreign key, nullable in migration | Owning account |
| `collection` | `collection_id` | UUID foreign key, nullable | Optional collection |
| `name` | `name` | varchar(150), not null | Request name |
| `url` | `url` | varchar(2048), not null | Request URL |
| `method` | `method` | varchar(10), not null | HTTP method |
| `headersJson` | `headers_json` | text | Saved request headers |
| `body` | `request_body` | text | Saved request body |
| `createdAt` | `created_at` | timestamp, not null | Creation time |
| `updatedAt` | `updated_at` | timestamp, not null | Last update time |

Entity details:

- Lazy `@ManyToOne` to the owner.
- Lazy `@ManyToOne` to the collection.
- `@PrePersist` initializes both timestamps.
- `@PreUpdate` refreshes `updatedAt`.

The collection relationship is optional. The repository includes a query for saved requests with no collection, which is how ungrouped requests can be retrieved.

## 4.11 `ApiRequestExecution` — `api_request_executions`

**File:** `entity/ApiRequestExecution.java`

Purpose: stores execution history for a saved request.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Execution identifier |
| `savedRequest` | `saved_request_id` | UUID foreign key, not null | Saved request executed |
| `requestMethod` | `request_method` | varchar(10), not null | Method used |
| `requestUrl` | `request_url` | varchar(2048), not null | URL used |
| `executionStatus` | `execution_status` | varchar(30) | Application execution outcome |
| `statusCode` | `status_code` | integer | HTTP response status |
| `responseTimeMs` | `response_time_ms` | bigint | Response duration |
| `responseBody` | `response_body` | text | Captured response body |
| `responseHeadersJson` | `response_headers_json` | text | Captured response headers |
| `errorMessage` | `error_message` | varchar(2000) | Error information |
| `executedAt` | `executed_at` | timestamp, not null | Execution time |
| `responseBodyTruncated` | `response_body_truncated` | boolean, not null | Whether response body was truncated |
| `environmentId` | `environment_id` | UUID, nullable, no FK in migration | Environment identifier used |
| `environmentName` | `environment_name` | varchar(100) | Environment name snapshot |

Entity details:

- Required lazy `@ManyToOne` to `ApiSavedRequest`.
- Index `idx_execution_request_time` covers `(saved_request_id, executed_at)`.
- `@PrePersist` sets `executedAt`.
- `environmentId` is a plain UUID field in the entity, not a JPA relationship.
- The migration does not define a foreign key from `environment_id` to `api_environments`.

The environment name is stored alongside the ID as a historical snapshot. This can preserve the label used at execution time even if the environment is later renamed. The precise snapshot logic should be read in `ApiRequestExecutionService`.

## 4.12 `ApiEnvironment` — `api_environments`

**File:** `entity/ApiEnvironment.java`

Purpose: stores a named collection of variables for request execution.

| Field | Column | Type/constraint | Meaning |
|---|---|---|---|
| `id` | `id` | UUID, primary key | Environment identifier |
| `owner` | `user_id` | UUID foreign key, nullable in migration | Owning account |
| `name` | `name` | varchar(100), not null | Environment name |
| `variablesJson` | `variables_json` | text | Variables serialized as JSON text |
| `createdAt` | `created_at` | timestamp, not null | Creation time |
| `updatedAt` | `updated_at` | timestamp, not null | Last update time |

Entity details:

- Lazy `@ManyToOne` to `UserAccount`.
- `@PrePersist` initializes both timestamps.
- `@PreUpdate` refreshes `updatedAt`.

The variables are stored as a text JSON document rather than as one relational row per variable. The trade-off and resolution behavior are covered in the Environment Management chapter.

## 5. Relationship model

The migration's foreign keys establish these relationships:

```text
UserAccount
  |-- ApiMonitor
  |      |-- MonitoringResult
  |      |-- Incident
  |             |-- UserNotification (optional incident link)
  |
  |-- UserNotification
  |-- WebhookEndpoint
  |      |-- WebhookEvent
  |             |-- WebhookReplay
  |
  |-- ApiRequestCollection
  |      |-- ApiSavedRequest (optional collection)
  |             |-- ApiRequestExecution
  |
  |-- ApiSavedRequest (owner relationship)
  |-- ApiEnvironment
```

### Relationship cardinality

| Parent | Child | Cardinality represented by child FK | Notes |
|---|---|---|---|
| UserAccount | ApiMonitor | One-to-many conceptually | Each monitor has one owner reference; owner column is nullable in V1 SQL. |
| ApiMonitor | MonitoringResult | One-to-many | Each result references one monitor. |
| ApiMonitor | Incident | One-to-many | Each incident references one monitor. |
| UserAccount | UserNotification | One-to-many | Each notification has one required recipient. |
| Incident | UserNotification | One-to-many, optional from notification | A notification may have no incident. |
| UserAccount | WebhookEndpoint | One-to-many conceptually | Endpoint owner is nullable in V1 SQL. |
| WebhookEndpoint | WebhookEvent | One-to-many | Each event references one endpoint. |
| WebhookEvent | WebhookReplay | One-to-many | Each replay references one event. |
| UserAccount | ApiRequestCollection | One-to-many conceptually | Collection owner is nullable in V1 SQL. |
| ApiRequestCollection | ApiSavedRequest | One-to-many, optional from saved request | A saved request can have no collection. |
| UserAccount | ApiSavedRequest | One-to-many conceptually | Saved request owner is nullable in V1 SQL. |
| ApiSavedRequest | ApiRequestExecution | One-to-many | Each execution references one saved request. |
| UserAccount | ApiEnvironment | One-to-many conceptually | Environment owner is nullable in V1 SQL. |

The entities primarily declare relationships from child to parent using `@ManyToOne`. There are no inverse parent-side `@OneToMany` collections in these entity classes. The relationship still exists in the database through foreign keys and can be queried through repositories.

### Why `ManyToOne` is used so often

A monitoring result belongs to one monitor, while a monitor can have many results. The foreign key therefore belongs in `monitoring_results`, the child table. The same pattern is used for webhook events, replays, incidents, notifications, and request executions.

This avoids storing a variable-length list of child IDs in a parent row.

## 6. Foreign keys and referential integrity

The V1 migration creates foreign keys for:

- `api_monitors.user_id` → `user_accounts.id`
- `api_environments.user_id` → `user_accounts.id`
- `api_request_collections.user_id` → `user_accounts.id`
- `api_saved_requests.user_id` → `user_accounts.id`
- `api_saved_requests.collection_id` → `api_request_collections.id`
- `api_request_executions.saved_request_id` → `api_saved_requests.id`
- `monitoring_results.monitor_id` → `api_monitors.id`
- `incidents.monitor_id` → `api_monitors.id`
- `user_notifications.user_id` → `user_accounts.id`
- `user_notifications.incident_id` → `incidents.id`
- `webhook_endpoints.user_id` → `user_accounts.id`
- `webhook_events.endpoint_id` → `webhook_endpoints.id`
- `webhook_replays.event_id` → `webhook_events.id`

The migration does not specify explicit `ON DELETE CASCADE` actions. Do not assume deleting a parent automatically deletes its children. PostgreSQL's default foreign-key behavior prevents deletion of a referenced parent unless dependent rows are handled first or the constraint is changed.

`api_request_executions.environment_id` is not a foreign key in the migration.

## 7. Index strategy

The migration creates these explicit secondary indexes:

| Index | Columns | Main access pattern it supports |
|---|---|---|
| `idx_execution_request_time` | `api_request_executions(saved_request_id, executed_at)` | Recent execution history for a saved request |
| `idx_incidents_monitor_started` | `incidents(monitor_id, started_at)` | Incident history for a monitor |
| `idx_incidents_status` | `incidents(status)` | Filtering incidents by status |
| `idx_monitor_checked_at` | `monitoring_results(monitor_id, checked_at)` | Monitoring history for a monitor |
| `idx_notifications_user_created` | `user_notifications(user_id, created_at)` | Recent notifications for a user |
| `idx_notifications_user_read` | `user_notifications(user_id, read_at)` | Read/unread filtering for a user |
| `idx_replay_event` | `webhook_replays(event_id, replayed_at)` | Replay history for an event |
| `idx_webhook_event_received` | `webhook_events(endpoint_id, received_at)` | Recent received events for an endpoint |

PostgreSQL also creates indexes for primary-key and unique constraints, including the unique email and token hash constraints.

### Why composite indexes?

A composite index can support queries that filter by the leading column and then order/filter by the next column. For example, `(monitor_id, checked_at)` is suited to retrieving a monitor's check history by time.

The index column order matters. An index beginning with `monitor_id` is not generally equivalent to one beginning with `checked_at`.

### Important observation

The V1 migration does not define explicit indexes on every `user_id` ownership column. Some queries filter by owner ID. Whether additional indexes are warranted should be decided using actual query plans and data volume, not by adding indexes indiscriminately. Additional indexes consume storage and add write overhead.

## 8. Repository layer and query patterns

Repositories extend Spring Data JPA interfaces and use derived query methods and custom queries.

### 8.1 Owner-scoped repository methods

Examples from the source:

- `ApiMonitorRepository.findAllByOwner_IdOrderByCreatedAtDesc(...)`
- `ApiMonitorRepository.findByIdAndOwner_Id(...)`
- `ApiEnvironmentRepository.findAllByOwner_IdOrderByUpdatedAtDesc(...)`
- `ApiSavedRequestRepository.findAllByOwner_IdOrderByUpdatedAtDesc(...)`
- `WebhookEndpointRepository.findByIdAndOwner_Id(...)`
- `IncidentRepository.findByIdAndMonitor_Owner_Id(...)`

Spring Data parses property paths such as `Owner_Id` and creates the corresponding query.

**Why include owner ID in the lookup?** It makes the ownership condition part of the database query. A user should not be able to access another user's object merely by supplying its UUID. The service layer should obtain the authenticated user's ID and use owner-scoped repository methods.

A UUID is an identifier, not proof of permission.

### 8.2 Bounded history queries

Examples:

- `findTop20ByMonitor_IdOrderByCheckedAtDesc`
- `findTop50ByRecipient_IdOrderByCreatedAtDesc`
- `findTop50ByEndpoint_IdAndEndpoint_Owner_IdOrderByReceivedAtDesc`
- `findTop50ByEvent_IdAndEvent_Endpoint_Owner_IdOrderByReplayedAtDesc`

These methods limit the amount of history returned and sort newest-first. Bounded result sets help avoid loading an unbounded history collection into memory for one request.

### 8.3 Aggregation and projection queries

The repository layer includes custom queries for monitoring, incidents, and webhook analytics. Interface projections include:

- `MonitoringStatsProjection`
- `DailyMonitoringStatsProjection`
- `DailyIncidentStatsProjection`
- `WebhookHourlyStatsProjection`

These allow query results to be mapped to a small read model rather than a complete entity. The actual SQL/JPQL aggregation logic and the reason for each projection will be detailed in the Analytics module document.

## 9. Flyway migration design

**File:** `src/main/resources/db/migration/V1__initial_schema.sql`

The V1 file is a schema-only PostgreSQL dump used as the initial migration for a new database. It creates the application tables, primary keys, unique constraints, secondary indexes, and foreign keys.

Flyway tracks applied migrations in `flyway_schema_history`.

### 9.1 Versioned migration naming

The filename follows the Flyway versioned migration pattern:

```text
V1__initial_schema.sql
```

- `V` identifies a versioned migration.
- `1` is the migration version.
- `__` separates version from description.
- `initial_schema` describes the migration.

Future schema changes should be added as new migration files, for example:

```text
V2__add_monitor_timeout.sql
V3__add_user_status.sql
```

Do not edit an already-applied migration in a deployed environment. Add a new migration so the history remains reproducible.

### 9.2 Existing database baseline versus fresh database migration

The project was adopted onto an existing local database by creating a Flyway baseline record at version 1. A separate empty test database was used to verify that V1 applies as a SQL migration.

That distinction matters:

- On an existing database, the baseline tells Flyway that the pre-existing schema corresponds to a chosen version; it does not run V1 as a normal migration.
- On an empty database, V1 is applied to create the schema.
- The current configuration has `baseline-on-migrate=false`, so automatic baselining of a non-empty schema is disabled.

When documenting an environment, inspect its `flyway_schema_history` rather than assuming every database reached its schema through the same path.

### 9.3 Why Flyway instead of relying on Hibernate `update`?

Flyway scripts are explicit, reviewable, ordered, and can include schema changes that ORM auto-update does not safely express. Hibernate `validate` then checks entity/schema compatibility without silently changing the schema.

## 10. Important schema/entity observations to track

These are factual observations from the uploaded V1 migration and entity mappings. They should be reviewed before production; they are not silently treated as already fixed.

1. **Owner nullability differs for monitors:** `ApiMonitor.owner` is mapped `optional=false` and `nullable=false`, while V1's `api_monitors.user_id` column is nullable in SQL.
2. **Other owner references are nullable:** the V1 migration allows null `user_id` for environments, collections, saved requests, and webhook endpoints; their entity mappings also do not declare these owner relationships as required.
3. **No FK for execution environment:** `ApiRequestExecution.environmentId` is a UUID field without a JPA relationship, and V1 has no FK to `api_environments`.
4. **No active-incident uniqueness constraint:** the schema does not enforce one active incident per monitor. The application workflow manages the normal transition, but concurrent scheduler execution should be considered separately.
5. **No cascade delete clauses:** the migration's foreign keys do not specify `ON DELETE CASCADE`.
6. **JSON stored as text:** headers and variables are stored in text columns containing JSON, not PostgreSQL `jsonb`.
7. **Timestamps use `timestamp without time zone`:** the V1 schema uses PostgreSQL timestamp columns without time zone. The Java entities use `LocalDateTime`. Time-zone policy should be considered before multi-region or cross-time-zone operation.
8. **Limited explicit owner indexes:** several owner-scoped repository methods exist, but the migration does not add a secondary index for every owner column.

## 11. Why PostgreSQL and relational modelling?

TraceNest's data has clear relationships:

- a result belongs to a monitor;
- a replay belongs to an event;
- an execution belongs to a saved request;
- a notification belongs to a recipient;
- records are scoped to an owner.

A relational database provides primary keys, foreign keys, unique constraints, transactions, and query capabilities across these related records.

PostgreSQL also provides UUID support, indexing, aggregation, and native SQL capabilities used by the reporting repositories.

### Why not put everything into one JSON document?

A single large JSON document would make relationships, owner scoping, uniqueness, and historical querying harder to enforce consistently. TraceNest uses JSON text selectively for flexible structures such as headers and environment variables, while keeping the main domain records relational.

### Why not use a separate database per module?

The current backend is a modular monolith. One PostgreSQL database keeps local development, transactions, backup, and operations simpler. Separate databases would add deployment and consistency complexity that is not currently required by the source architecture.

## 12. Interview-ready explanations

### Q1. Why did you use UUID primary keys?

> All major TraceNest entities use UUID identifiers. UUIDs provide globally unique identifiers without depending on a central sequential counter and are convenient for resource identifiers exposed through APIs. They are not treated as authorization; the application still checks ownership.

### Q2. How do you model monitoring history?

> The current state is stored on `ApiMonitor`, while each individual check is stored as a separate `MonitoringResult`. This separates the latest status from historical observations and supports uptime, latency, and trend reporting. A composite index on monitor ID and check time supports history queries.

### Q3. Why do you use `ManyToOne` relationships?

> A child record belongs to one parent, while the parent can have many children. For example, one monitor can have many monitoring results. The foreign key is stored in the child table, which is a natural relational representation and avoids storing child ID lists in the parent row.

### Q4. How do you prevent one user from reading another user's data?

> Owner-scoped repository methods include the authenticated owner's ID in the database lookup. Instead of loading a resource by UUID alone, the service queries by both resource ID and owner ID. The UUID is not considered proof of authorization.

### Q5. Why store `readAt` instead of an `isRead` boolean?

> A nullable read timestamp represents both state and time. Null means unread; a populated timestamp means read and records when the user read it. This avoids maintaining a separate boolean and timestamp that could disagree.

### Q6. Why store each webhook replay as a separate record?

> A webhook event can be replayed multiple times. Each replay row preserves its own destination, outcome, response status, duration, error, and replay time. This creates an audit/history trail rather than overwriting the previous attempt.

### Q7. Why use Flyway?

> Flyway makes schema changes versioned and explicit. Each migration is an ordered SQL change recorded in the schema history table. Hibernate is set to validate mappings rather than update the schema automatically, which makes database changes more controlled and reviewable.

### Q8. What is the purpose of a composite index?

> A composite index stores keys in a defined column order. For example, `(monitor_id, checked_at)` supports retrieving a monitor's history by time. The leading column matters, so index design should follow actual query filters and sort order.

## 13. Source files covered

This document was prepared from the actual uploaded source:

- all 12 files under `entity/`;
- all 12 repository interfaces under `repository/`;
- `src/main/resources/db/migration/V1__initial_schema.sql`;
- `application.properties` for Flyway/JPA settings.

The next module documents will explain how these entities and repositories are used by the business services.
