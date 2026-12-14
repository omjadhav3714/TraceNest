
# TraceNest Backend — Document 08
# Incident Management and In-App Notifications

**Technology Stack:** Java 17, Spring Boot 4.2.0, Spring Data JPA, PostgreSQL, Spring Security, JWT

---

# 1. Purpose and Scope

Incident Management is responsible for tracking API failures detected by TraceNest's monitoring engine.

When a monitored API becomes unavailable or starts returning an unsuccessful response, TraceNest creates an incident.

When the API becomes healthy again, TraceNest resolves the active incident.

The notification module informs the monitor owner about important incident lifecycle events.

This document covers:

1. Incident creation.
2. Incident status management.
3. Duplicate incident prevention.
4. Incident acknowledgement.
5. Manual incident resolution.
6. Incident retrieval and ownership validation.
7. In-app notification creation.
8. Notification listing.
9. Unread notification count.
10. Marking individual notifications as read.
11. Marking all notifications as read.
12. Design decisions, trade-offs and interview explanations.

## 1.1 Why Does TraceNest Need Incident Management?

API monitoring tells us whether an endpoint is healthy.

However, simply storing monitoring results is not enough.

Consider this sequence:

```text
10:00 AM -> API UP
10:01 AM -> API UP
10:02 AM -> API DOWN
10:03 AM -> API DOWN
10:04 AM -> API DOWN
10:05 AM -> API UP
```

Without incident management, TraceNest would only store repeated DOWN results.

The user would have to inspect monitoring history to understand what happened.

Incident Management converts these monitoring results into a meaningful lifecycle:

```text
API becomes DOWN
       |
       v
Create Incident
       |
       v
Incident remains active
       |
       v
API becomes UP
       |
       v
Resolve Incident
```

This gives users a clear record of outages rather than just a collection of individual failed checks.

---

# 2. High-Level Architecture

The incident module is connected directly to the monitoring engine.

```text
Monitoring Engine
       |
       v
Execute API Health Check
       |
       v
Determine Monitoring Status
       |
       +--------------------+
       |                    |
       v                    v
      UP                   DOWN
       |                    |
       v                    v
Check Active          Check Active
Incident              Incident
       |                    |
       v                    v
Resolve Existing      Create or Update
Incident              Incident
       |                    |
       v                    v
Create Resolved       Create Opened
Notification          Notification
```

The notification management flow is separate:

```text
Client
  |
  v
NotificationController
  |
  v
NotificationService
  |
  v
UserNotificationRepository
  |
  v
PostgreSQL
```

The incident service is responsible for the incident lifecycle.

The notification service is responsible for notification retrieval and read-state operations.

---

# 3. Package Structure

The important classes are organized into the existing TraceNest packages.

## 3.1 Incident Management

```text
com.tracenest.backend
    |
    +-- controller
    |      |
    |      +-- IncidentController
    |
    +-- service
    |      |
    |      +-- IncidentService
    |
    +-- entity
    |      |
    |      +-- Incident
    |
    +-- repository
    |      |
    |      +-- IncidentRepository
    |
    +-- dto
           |
           +-- IncidentResponse
```

## 3.2 Notification Management

```text
com.tracenest.backend
    |
    +-- controller
    |      |
    |      +-- NotificationController
    |
    +-- service
    |      |
    |      +-- NotificationService
    |
    +-- entity
    |      |
    |      +-- UserNotification
    |
    +-- repository
    |      |
    |      +-- UserNotificationRepository
    |
    +-- dto
           |
           +-- NotificationResponse
           |
           +-- UnreadNotificationResponse
```

The separation keeps incident lifecycle logic distinct from notification read-state and retrieval logic.

---

# 4. Incident Entity

The entity is:

```text
entity/Incident.java
```

The database table is:

```text
incidents
```

An incident represents an outage or failure period associated with a monitored API.

## 4.1 Important Fields

| Field | Purpose |
|---|---|
| id | Unique incident UUID |
| monitor | Associated API monitor |
| status | Current incident lifecycle status |
| severity | Incident severity |
| errorMessage | Failure information |
| startedAt | Time incident started |
| acknowledgedAt | Time incident was acknowledged |
| resolvedAt | Time incident was resolved |
| createdAt | Record creation time |
| updatedAt | Last update time |

The entity uses UUID-based identity and JPA lifecycle callbacks for timestamp management.

## 4.2 Incident Status

The implementation supports three incident statuses.

| Status | Meaning |
|---|---|
| OPEN | Incident has been created and is awaiting acknowledgement or resolution |
| ACKNOWLEDGED | Someone has acknowledged the incident |
| RESOLVED | Incident has been resolved |

The important distinction is that an acknowledged incident is still active.

Acknowledgement does not mean the underlying API has recovered.

## 4.3 Incident Severity

The incident entity supports:

- LOW
- MEDIUM
- HIGH
- CRITICAL

The default severity is HIGH.

The current monitoring integration creates new monitoring incidents with HIGH severity.

The severity field provides a structure for future prioritization and escalation features.

## 4.4 Timestamp Management

The entity uses lifecycle callbacks:

- `@PrePersist`
- `@PreUpdate`

`@PrePersist` initializes creation-related timestamps when a new record is inserted.

`@PreUpdate` updates the modification timestamp when an existing record is updated.

The implementation uses `LocalDateTime`.

This keeps timestamp handling inside the persistence model instead of requiring every service operation to manually manage every timestamp field.

---

# 5. Incident Repository

The repository is:

```text
repository/IncidentRepository.java
```

It extends Spring Data JPA repository functionality.

Its responsibility is database access for incidents.

The important query patterns include:

- Finding incidents belonging to a monitor.
- Finding incidents belonging to the authenticated monitor owner.
- Finding an incident by ID and owner.
- Finding an active incident associated with a monitor.

## 5.1 Why Use Repository Methods?

Spring Data JPA can generate queries from method names.

For example, a method following this pattern:

```java
findByIdAndMonitor_Owner_Id(...)
```

allows the application to retrieve an incident only when it belongs to the specified owner.

This avoids retrieving an incident by ID first and relying on the controller to decide whether the user can access it.

## 5.2 Active Incident Concept

An incident is considered active when its status is:

- OPEN
- ACKNOWLEDGED

RESOLVED incidents are no longer active.

This distinction is essential for preventing duplicate incidents.

An acknowledged incident must not be treated as resolved simply because it has been acknowledged.

---

# 6. Incident Service

The main business logic is implemented in:

```text
service/IncidentService.java
```

Important methods include:

```java
processMonitoringResult(...)
getAllIncidents(...)
getMonitorIncidents(...)
getIncident(...)
acknowledgeIncident(...)
resolveIncident(...)
```

The service coordinates monitoring results, incident persistence and notification creation.

## 6.1 Why Put Incident Logic in a Service?

Incident processing involves multiple responsibilities:

- Determining whether an incident should be created.
- Checking whether an active incident already exists.
- Updating an existing incident.
- Resolving an incident.
- Setting timestamps.
- Creating notifications.

These operations belong in the service layer rather than in the monitoring controller or repository.

The monitoring engine can invoke the service without needing to know the internal database operations involved in incident management.

---

# 7. Automatic Incident Creation

The monitoring engine invokes incident processing after a monitoring result is obtained.

When a monitored API returns DOWN, the incident service checks whether an active incident already exists.

There are two possible cases.

## 7.1 Case One: No Active Incident Exists

Example:

```text
Monitor: Google API
Previous Status: UP
Current Status: DOWN
Active Incident: No
```

TraceNest creates a new incident.

The initial values are:

```text
status       = OPEN
severity     = HIGH
startedAt    = current time
resolvedAt   = null
```

The incident is associated with the relevant API monitor.

The service also creates an incident-opened notification for the monitor owner.

Conceptually:

```text
Monitoring Result = DOWN
          |
          v
Find Active Incident
          |
          v
No Active Incident
          |
          v
Create Incident
          |
          v
Save Incident
          |
          v
Create INCIDENT_OPENED Notification
```

## 7.2 Case Two: An Active Incident Already Exists

Example:

```text
Monitor: Google API

10:00 -> DOWN
10:01 -> DOWN
10:02 -> DOWN
```

If TraceNest created a new incident for every failed monitoring check, the database would contain multiple incidents for the same continuous outage.

That would make the incident history misleading.

Instead, the service checks for an existing active incident.

If one exists, it updates the existing incident rather than creating another one.

The implementation therefore avoids creating a new incident for every repeated DOWN result during the same active incident period.

## 7.3 Why Is This Important?

Consider a monitor configured to execute every 10 seconds.

If an API remains unavailable for 10 minutes, it could generate many failed monitoring results.

Those results should not automatically become dozens of separate incidents.

The incident represents the continuous failure period.

Monitoring results preserve individual checks; incidents represent the broader outage.

These are two different levels of information.

---

# 8. Automatic Incident Resolution

When the monitoring engine detects that an API has returned to UP, the incident service checks whether an active incident exists.

If an active incident exists, it resolves it.

Example:

```text
10:00 -> DOWN
10:01 -> DOWN
10:02 -> DOWN
10:03 -> UP
```

The incident lifecycle becomes:

```text
OPEN
  |
  v
RESOLVED
```

The service updates:

```text
status     = RESOLVED
resolvedAt = current time
```

It also creates an `INCIDENT_RESOLVED` notification for the monitor owner.

Conceptually:

```text
Monitoring Result = UP
         |
         v
Find Active Incident
         |
         v
Active Incident Found
         |
         v
Set Status = RESOLVED
         |
         v
Set resolvedAt
         |
         v
Save Incident
         |
         v
Create INCIDENT_RESOLVED Notification
```

## 8.1 What If the API Is Already UP and No Active Incident Exists?

Nothing needs to be resolved.

The service does not create a resolution notification for an incident that does not exist.

This prevents unnecessary notifications during normal monitoring.

## 8.2 What If the API Goes DOWN Again Later?

Once the previous incident is RESOLVED, a subsequent DOWN result can create a new incident.

For example:

```text
Incident 1:
10:00 -> OPEN
10:10 -> RESOLVED

Incident 2:
11:00 -> OPEN
11:15 -> RESOLVED
```

These represent two separate outage periods.

---

# 9. Incident Lifecycle

The complete lifecycle is:

```text
             DOWN
              |
              v
            OPEN
              |
              | Acknowledge
              v
        ACKNOWLEDGED
              |
              | API recovers
              v
          RESOLVED
```

An incident can also be resolved without first being acknowledged.

```text
OPEN
  |
  | API recovers
  v
RESOLVED
```

The important rules are:

1. A new DOWN condition creates an incident when no active incident exists.
2. Repeated DOWN results do not create duplicate active incidents.
3. Acknowledgement changes OPEN to ACKNOWLEDGED.
4. ACKNOWLEDGED remains an active incident status.
5. A monitoring UP result resolves an active incident.
6. A later DOWN after resolution can create a new incident.

---

# 10. Manual Incident Acknowledgement

The service provides:

```java
acknowledgeIncident(...)
```

Acknowledgement indicates that a user has noticed or taken ownership of an incident.

For example:

```text
Incident Status: OPEN

User acknowledges incident.

Incident Status: ACKNOWLEDGED
```

The service updates the status and acknowledgement timestamp.

Conceptually:

```text
OPEN
  |
  v
ACKNOWLEDGED
```

## 10.1 Why Acknowledgement Is Different From Resolution

Consider a production API that is unavailable.

An engineer sees the incident and starts investigating.

The incident should no longer appear as unacknowledged, but the API may still be down.

Therefore:

- Acknowledgement means someone has recognized the problem.
- Resolution means the incident has been closed.

These represent different operational states.

## 10.2 Why Store acknowledgedAt?

The acknowledgement timestamp provides an audit point.

It can help answer:

- When was the incident noticed?
- How long did acknowledgement take?
- How long did the incident remain unacknowledged?

This information can support future operational analytics.

---

# 11. Manual Incident Resolution

The service also provides:

```java
resolveIncident(...)
```

This allows an authorized user to manually resolve an incident.

For example, an engineer may investigate an incident and determine that it has been handled.

The service updates the incident status to RESOLVED and records its resolution timestamp.

Manual resolution is separate from automatic resolution triggered by a monitoring UP result.

The implementation should be understood as two ways to reach the resolved state:

1. Monitoring detects recovery.
2. An authorized user manually resolves the incident.

The exact notification behavior should be reviewed in the service implementation when changing this workflow; the automatic monitoring transitions are the confirmed notification integration.

---

# 12. Incident Controller and Endpoints

The controller is:

```text
controller/IncidentController.java
```

Its responsibility is to expose incident operations over HTTP.

The incident APIs are protected by JWT authentication.

## 12.1 List All Incidents

```http
GET /api/incidents
```

Returns incidents belonging to the authenticated user.

## 12.2 List Incidents for a Monitor

```http
GET /api/incidents/monitor/{monitorId}
```

Returns incidents associated with a particular monitor, subject to ownership validation.

## 12.3 Get Incident Details

```http
GET /api/incidents/{incidentId}
```

Returns details for an incident belonging to the authenticated user.

## 12.4 Acknowledge Incident

```http
PATCH /api/incidents/{incidentId}/acknowledge
```

Acknowledges an incident.

The incident moves from OPEN to ACKNOWLEDGED.

## 12.5 Resolve Incident

```http
PATCH /api/incidents/{incidentId}/resolve
```

Manually resolves an incident.

---

# 13. Incident Response DTO

The response DTO is:

```text
dto/IncidentResponse.java
```

It provides an API-facing representation of an incident.

The response includes information such as:

- Incident ID.
- Monitor ID.
- Monitor name.
- Incident status.
- Severity.
- Error message.
- Start timestamp.
- Acknowledgement timestamp.
- Resolution timestamp.
- Creation timestamp.
- Last update timestamp.

## 13.1 Why Use a DTO Instead of Returning the Entity?

Returning a JPA entity directly can expose internal persistence details.

It can also create problems involving:

- Lazy-loaded relationships.
- Recursive serialization.
- Accidental exposure of internal fields.
- Tight coupling between database structure and API response structure.

A DTO provides control over the information returned to the client.

It also allows the API response to evolve independently of the database entity.

---

# 14. Ownership and Security

Incidents contain operational information about a user's monitored APIs.

Therefore, incident access must be restricted to the monitor owner.

TraceNest uses the authenticated user's identity from Spring Security.

The service retrieves the owner ID from the security context rather than trusting an owner ID supplied by the client.

Conceptually:

```text
Incoming Request
       |
       v
JWT Authentication
       |
       v
Security Context
       |
       v
Authenticated User UUID
       |
       v
Incident Service
       |
       v
Owner-Scoped Repository Query
       |
       v
Return Authorized Incident
```

## 14.1 Why Use Owner-Scoped Repository Queries?

Imagine User A knows the UUID of an incident belonging to User B.

If the application retrieves incidents using only:

```java
findById(incidentId)
```

it must perform a separate ownership check.

An owner-scoped query makes the ownership requirement part of the database lookup itself.

Conceptually:

```java
findByIdAndMonitor_Owner_Id(incidentId, ownerId)
```

If the incident does not belong to the authenticated user, the application treats it as not found.

This also avoids unnecessarily revealing whether another user's incident exists.

---

# 15. Duplicate Incident Prevention

One of the most important pieces of incident business logic is preventing duplicate active incidents.

Without this behavior, every failed health check could create a new incident.

TraceNest checks for an active incident before creating another one.

The active statuses are:

```text
OPEN
ACKNOWLEDGED
```

RESOLVED is not active.

## 15.1 Example

Suppose the monitor checks an endpoint every 10 seconds.

```text
Check 1 -> DOWN
Check 2 -> DOWN
Check 3 -> DOWN
Check 4 -> DOWN
Check 5 -> UP
```

Expected incident behavior:

```text
Check 1 -> Create Incident 1
Check 2 -> Reuse Incident 1
Check 3 -> Reuse Incident 1
Check 4 -> Reuse Incident 1
Check 5 -> Resolve Incident 1
```

Only one incident is created for the continuous outage.

## 15.2 Important Concurrency Limitation

The application-level active-incident check prevents duplicates during normal sequential processing.

However, two concurrent processing operations could theoretically both check for an active incident before either has inserted one.

That creates a possible race condition.

The current implementation should not be described as having complete database-level duplicate protection.

A stronger future implementation could use:

- A database constraint that enforces one active incident per monitor.
- Transactional coordination.
- Appropriate locking.
- A carefully designed atomic insert/update strategy.

This is an important distinction between application-level logic and database-enforced consistency.

---

# 16. In-App Notifications

The notification entity is:

```text
entity/UserNotification.java
```

The database table is:

```text
user_notifications
```

Notifications allow TraceNest to communicate important events to users inside the application.

The current implementation focuses on in-app notifications.

Firebase Cloud Messaging and paid push-notification infrastructure were intentionally not included.

## 16.1 Why In-App Notifications?

TraceNest needs to inform users when important monitoring events occur.

For example:

- An API goes DOWN.
- An active incident is resolved.

An in-app notification system provides this functionality without requiring an external push-notification provider.

The user can retrieve notifications when using the application.

## 16.2 Notification Entity Fields

The `UserNotification` entity contains:

| Field | Purpose |
|---|---|
| id | Unique notification UUID |
| recipient | User receiving the notification |
| incident | Optional associated incident |
| type | Notification event type |
| title | Notification title |
| message | Notification description |
| readAt | Time notification was marked as read |
| createdAt | Notification creation timestamp |

The recipient is a mandatory relationship to `UserAccount`.

The incident relationship is optional.

This allows the notification model to support notifications that are not necessarily associated with an incident in the future.

## 16.3 Notification Types

The incident integration creates two notification types:

```text
INCIDENT_OPENED
INCIDENT_RESOLVED
```

### INCIDENT_OPENED

Created when a new incident is opened.

Example:

```text
Title: API Incident Opened

Message:
A monitored API has entered a DOWN state.
```

### INCIDENT_RESOLVED

Created when an active incident is resolved by the monitoring lifecycle.

Example:

```text
Title: API Incident Resolved

Message:
A previously active API incident has been resolved.
```

The actual title and message strings are defined by the implementation.

The notification is associated with the monitor owner.

---

# 17. Notification Creation Flow

The incident service integrates notification creation with incident lifecycle transitions.

## 17.1 Incident Opened Notification

```text
Monitoring Result = DOWN
          |
          v
No Active Incident?
          |
          v
Create New Incident
          |
          v
Save Incident
          |
          v
Create UserNotification
          |
          v
Type = INCIDENT_OPENED
          |
          v
Recipient = Monitor Owner
```

## 17.2 Incident Resolved Notification

```text
Monitoring Result = UP
          |
          v
Active Incident Found
          |
          v
Resolve Incident
          |
          v
Save Incident
          |
          v
Create UserNotification
          |
          v
Type = INCIDENT_RESOLVED
          |
          v
Recipient = Monitor Owner
```

## 17.3 Why Notify Only on Lifecycle Transitions?

Consider a continuously failing API.

```text
DOWN
DOWN
DOWN
DOWN
DOWN
```

If TraceNest created a notification for every failed check, the user would receive repeated notifications about the same outage.

Instead, notifications are tied to incident lifecycle transitions.

This produces a more useful experience:

```text
First DOWN -> INCIDENT_OPENED
Repeated DOWN -> No new notification
UP -> INCIDENT_RESOLVED
```

This is an important design decision.

Monitoring results may occur frequently, but incident notifications should represent meaningful changes.

---

# 18. Notification Repository

The repository is:

```text
repository/UserNotificationRepository.java
```

It provides database operations for notification retrieval and read-state management.

The important query capabilities include:

1. Retrieving the latest 50 notifications for a user.
2. Finding a notification by ID and recipient.
3. Counting unread notifications.
4. Marking all notifications as read.

## 18.1 Latest 50 Notifications

The notification list is bounded to the latest 50 records, ordered by creation time descending.

Conceptually:

```text
Newest Notification
        |
        v
Second Newest
        |
        v
...
        |
        v
50th Newest
```

This prevents the application from loading an unlimited notification history.

## 18.2 Unread Count

The repository provides a count of notifications that have not been read.

The unread condition is represented by:

```text
readAt IS NULL
```

This is efficient because the application does not need to retrieve every notification just to calculate the unread count.

## 18.3 Owner-Scoped Lookup

A notification is retrieved using both its ID and recipient identity.

This prevents one user from marking another user's notification as read.

---

# 19. Notification Service

The service is:

```text
service/NotificationService.java
```

Its responsibilities include:

- Listing notifications for the authenticated user.
- Calculating unread notification count.
- Marking one notification as read.
- Marking all notifications as read.
- Converting entities into response DTOs.

The service uses the authenticated principal UUID to identify the recipient.

The client does not choose which user's notifications to retrieve.

---

# 20. Notification Controller and Endpoints

The controller is:

```text
controller/NotificationController.java
```

All notification management endpoints require authentication.

## 20.1 Get Notifications

```http
GET /api/notifications
```

Returns the latest 50 notifications belonging to the authenticated user.

## 20.2 Get Unread Notification Count

```http
GET /api/notifications/unread-count
```

Returns the unread notification count.

Example response:

```json
{
  "unreadCount": 3
}
```

The response DTO is:

```text
UnreadNotificationResponse
```

## 20.3 Mark One Notification as Read

```http
PATCH /api/notifications/{notificationId}/read
```

Marks a specific notification as read.

The service:

1. Gets the authenticated user ID.
2. Retrieves the notification using notification ID and recipient ID.
3. Updates `readAt`.
4. Saves the updated notification.

The read timestamp is set using the current local date and time.

## 20.4 Mark All Notifications as Read

```http
PATCH /api/notifications/read-all
```

Marks all notifications belonging to the authenticated user as read.

The repository performs the bulk update through its `markAllAsRead` operation.

This avoids retrieving and updating every notification individually in application code.

---

# 21. Notification Response DTOs

Two response DTOs are used.

## 21.1 NotificationResponse

```text
dto/NotificationResponse.java
```

It exposes:

| Field | Purpose |
|---|---|
| id | Notification UUID |
| incidentId | Associated incident UUID, when present |
| type | Notification type |
| title | Notification title |
| message | Notification message |
| readAt | Read timestamp, or null |
| createdAt | Creation timestamp |

The DTO provides the information needed by the frontend notification list.

## 21.2 UnreadNotificationResponse

```text
dto/UnreadNotificationResponse.java
```

It exposes the unread notification count.

Example:

```json
{
  "unreadCount": 5
}
```

Keeping this response small avoids returning the complete notification list just to display a badge count.

---

# 22. Notification Read-State Model

The notification read state is represented by `readAt`.

```text
readAt = null
```

means the notification is unread.

```text
readAt = timestamp
```

means the notification has been read.

## 22.1 Why Use a Timestamp Instead of a Boolean?

A boolean can represent only:

```text
read = true
read = false
```

A timestamp provides more information.

For example:

```text
readAt = 2026-12-08T10:30:00
```

This tells us when the notification was read.

That can support future analytics and user activity features.

## 22.2 Mark One Notification as Read

```text
Notification
     |
     v
Check Recipient
     |
     v
Set readAt
     |
     v
Save
```

## 22.3 Mark All Notifications as Read

```text
Authenticated User
        |
        v
Find User's Unread Notifications
        |
        v
Set readAt
        |
        v
Bulk Update
```

The operation is restricted to the authenticated recipient.

---

# 23. Database Relationships

The incident and notification entities use the existing relational model.

Conceptually:

```text
UserAccount
    |
    | One-to-Many
    |
ApiMonitor
    |
    | One-to-Many
    |
Incident
    |
    | Optional association
    |
UserNotification
    |
    | Many-to-One
    |
UserAccount (recipient)
```

More specifically:

- An API monitor belongs to a user.
- An incident belongs to a monitor.
- A notification belongs to a recipient.
- A notification may reference an incident.

This makes it possible to retrieve incident information and the corresponding notification without embedding the complete incident object inside the notification.

---

# 24. Database Indexes

The V1 migration includes notification indexes for common access patterns.

The relevant indexes are:

```text
idx_notifications_user_created
    (user_id, created_at)

idx_notifications_user_read
    (user_id, read_at)
```

## 24.1 Why Index user_id and created_at?

The notification list retrieves records belonging to a specific user and orders them by creation time.

The index helps support this query pattern.

## 24.2 Why Index user_id and read_at?

The unread count filters notifications by recipient and read state.

The index supports that access pattern.

Indexes should be selected based on actual query patterns rather than added indiscriminately.

---

# 25. Why Not Use Firebase Cloud Messaging?

Firebase Cloud Messaging can deliver push notifications to mobile devices.

However, the current TraceNest implementation intentionally uses in-app notifications only.

Reasons for keeping the first version simpler:

- No external push delivery dependency.
- No device-token registration workflow.
- No token lifecycle management.
- No background push handling.
- Fewer deployment and integration concerns.

The notification records remain in PostgreSQL and can be retrieved through authenticated APIs.

Push notifications can be considered later if the product requires real-time delivery while the application is closed.

---

# 26. Important Design Decisions and Trade-offs

## 26.1 Why Separate Incidents From Monitoring Results?

Monitoring results represent individual health checks.

Incidents represent continuous failure periods.

If every failed check became an incident, the incident list would become noisy and misleading.

The separation provides a clearer operational model.

## 26.2 Why Treat ACKNOWLEDGED as Active?

Acknowledgement means someone has seen the problem.

It does not mean the API is healthy.

Therefore, acknowledged incidents remain active until they are resolved.

## 26.3 Why Notify Only on Incident Transitions?

Repeated monitoring failures are not necessarily new events.

Notifications should represent meaningful state changes rather than every monitoring execution.

## 26.4 Why Use a Separate Notification Entity?

Notifications have their own lifecycle:

- Created.
- Listed.
- Read.
- Counted as unread.

Keeping them separate from incidents makes notification management independent.

It also allows future notification types that are not related to incidents.

## 26.5 Why Use readAt Instead of a Boolean?

A timestamp provides both read state and the time at which the notification was read.

## 26.6 Why Use Bulk Mark-All-Read?

A bulk database operation avoids loading and updating every notification individually.

This is more efficient when a user has many unread notifications.

## 26.7 Why Use Owner-Scoped Queries?

Incidents and notifications are user-specific data.

Owner-scoped repository methods enforce the ownership boundary at the database lookup level.

---

# 27. Known Limitations and Future Improvements

The following are potential improvements, not features that should be assumed to exist in the current implementation.

## 27.1 Duplicate Incident Race Condition

The current application-level active-incident check prevents duplicates during normal sequential processing.

However, concurrent processing can still create a race condition.

A future implementation could enforce one active incident per monitor at the database level or use stronger transactional coordination.

## 27.2 Notification Delivery

The current implementation stores in-app notifications.

It does not provide Firebase push delivery.

A future version could add:

- Firebase Cloud Messaging.
- Device registration.
- Push delivery retries.
- Device token invalidation.
- Delivery status tracking.

## 27.3 Notification Pagination

The current API returns the latest 50 notifications.

A future version could provide pagination for older notifications.

## 27.4 Notification Retention

A retention policy could periodically remove old notifications.

This would prevent indefinite growth of the notification table.

## 27.5 Notification Preferences

Users could eventually configure which incident events generate notifications.

For example:

- Incident opened.
- Incident resolved.
- Critical incidents only.

This is not part of the current implementation.

## 27.6 Incident Escalation

Future incident management could support:

- Escalation after a period of time.
- Severity changes.
- Assignment to team members.
- Incident comments.
- Resolution notes.
- Acknowledgement duration analytics.

## 27.7 Incident History and Audit Trail

The current entity records lifecycle timestamps.

A more advanced audit model could separately record every status transition, including the user or system component responsible for the change.

## 27.8 Transaction Consistency

Incident updates and notification creation should remain consistent.

A future hardening review should verify transactional boundaries so that an incident transition and its notification cannot become inconsistent after a partial failure.

---

# 28. Testing Checklist

## 28.1 Automatic Incident Creation

- [ ] Create an API monitor.
- [ ] Make the monitored endpoint return DOWN.
- [ ] Confirm an incident is created.
- [ ] Confirm status is OPEN.
- [ ] Confirm severity is HIGH.
- [ ] Confirm startedAt is populated.
- [ ] Confirm resolvedAt is null.
- [ ] Confirm the incident belongs to the correct monitor.

## 28.2 Duplicate Prevention

- [ ] Keep the endpoint DOWN across multiple checks.
- [ ] Confirm only one active incident exists.
- [ ] Confirm repeated DOWN results do not create additional active incidents.
- [ ] Confirm the existing incident remains active.

## 28.3 Automatic Resolution

- [ ] Make the endpoint return UP.
- [ ] Confirm the active incident becomes RESOLVED.
- [ ] Confirm resolvedAt is populated.
- [ ] Confirm a second UP result does not create another resolution transition.
- [ ] Make the endpoint DOWN again.
- [ ] Confirm a new incident can be created after the previous one is resolved.

## 28.4 Manual Acknowledgement

- [ ] Retrieve an OPEN incident.
- [ ] Acknowledge the incident.
- [ ] Confirm status becomes ACKNOWLEDGED.
- [ ] Confirm acknowledgedAt is populated.
- [ ] Confirm the incident is still considered active.
- [ ] Confirm repeated DOWN results do not create another active incident.

## 28.5 Manual Resolution

- [ ] Retrieve an active incident.
- [ ] Resolve it manually.
- [ ] Confirm status becomes RESOLVED.
- [ ] Confirm resolvedAt is populated.
- [ ] Confirm the incident no longer counts as active.

## 28.6 Incident Ownership

- [ ] Retrieve incidents using the owning user's JWT.
- [ ] Attempt to retrieve another user's incident.
- [ ] Attempt to acknowledge another user's incident.
- [ ] Attempt to resolve another user's incident.
- [ ] Confirm unauthorized access is rejected.

## 28.7 Notification Creation

- [ ] Trigger a new DOWN incident.
- [ ] Confirm an INCIDENT_OPENED notification is created.
- [ ] Confirm the notification recipient is the monitor owner.
- [ ] Repeat DOWN checks.
- [ ] Confirm duplicate notifications are not created.
- [ ] Recover the API.
- [ ] Confirm an INCIDENT_RESOLVED notification is created.
- [ ] Confirm it is associated with the correct incident.

## 28.8 Notification Retrieval

- [ ] Retrieve notifications.
- [ ] Confirm the latest 50 are returned.
- [ ] Confirm newest notifications appear first.
- [ ] Confirm only the authenticated user's notifications are returned.

## 28.9 Unread Count

- [ ] Create unread notifications.
- [ ] Retrieve unread count.
- [ ] Confirm the count is correct.
- [ ] Mark one notification as read.
- [ ] Confirm unread count decreases.

## 28.10 Read Operations

- [ ] Mark one notification as read.
- [ ] Confirm readAt is populated.
- [ ] Confirm another user's notification cannot be marked as read.
- [ ] Mark all notifications as read.
- [ ] Confirm unread count becomes zero.
- [ ] Confirm ownership restrictions apply to mark-all-read.

---

# 29. Interview-Ready Questions and Answers

## Q1. What is the difference between a monitoring result and an incident?

**Answer:**

A monitoring result represents one health-check execution. An incident represents a continuous failure period. Multiple failed checks can belong to one incident. This prevents the incident list from becoming noisy when an API remains unavailable across many monitoring intervals.

## Q2. How does TraceNest create incidents automatically?

**Answer:**

After the monitoring engine executes a health check, it passes the result to IncidentService. If the result is DOWN, the service checks whether an active incident already exists for the monitor. If none exists, it creates a new OPEN incident with HIGH severity. If one already exists, it updates the existing incident rather than creating another.

## Q3. How do you prevent duplicate incidents?

**Answer:**

Before creating an incident, the service checks for an active incident associated with the monitor. OPEN and ACKNOWLEDGED incidents are considered active. Repeated DOWN results therefore reuse the existing active incident. Database-level concurrency hardening could further protect against simultaneous creation attempts.

## Q4. Why is ACKNOWLEDGED still an active status?

**Answer:**

Acknowledgement means someone has seen the incident. It does not mean the API has recovered. The incident must remain active until it is actually resolved.

## Q5. How does automatic incident resolution work?

**Answer:**

When the monitoring engine detects an UP result, IncidentService checks for an active incident. If one exists, it changes the status to RESOLVED, sets resolvedAt and creates an incident-resolved notification for the monitor owner.

## Q6. Why do you create notifications only on lifecycle transitions?

**Answer:**

A monitor may execute checks every few seconds. Creating a notification for every failed check would generate unnecessary noise. Instead, TraceNest creates notifications when an incident opens or resolves. These represent meaningful operational changes.

## Q7. Why are incidents and notifications separate entities?

**Answer:**

An incident represents an operational failure. A notification represents information delivered to a user. They have different lifecycles. A notification can be read independently of the incident, and the notification model can support other event types in the future.

## Q8. Why use readAt instead of a boolean isRead?

**Answer:**

A timestamp tells us both whether a notification has been read and when it was read. This provides more information for future analytics and auditing.

## Q9. How do you retrieve unread notification counts efficiently?

**Answer:**

The repository performs a count query filtered by the authenticated recipient and notifications where readAt is null. The backend does not need to retrieve the entire notification list just to calculate the count.

## Q10. Why return only the latest 50 notifications?

**Answer:**

Notification history can grow continuously. Returning every notification would increase response size and database work. The current API returns the latest 50, which is sufficient for the initial in-app notification experience. Pagination can be introduced later.

## Q11. How do you prevent users from reading another user's notifications?

**Answer:**

The authenticated user ID is obtained from Spring Security. Notification retrieval and update queries include the recipient ID. Therefore, knowing another notification's UUID is not enough to access it.

## Q12. What is the difference between manual and automatic incident resolution?

**Answer:**

Automatic resolution happens when the monitoring engine detects that the API has returned to UP. Manual resolution is initiated by an authorized user through the incident management API. Both move the incident to RESOLVED, but they have different triggers.

## Q13. Why did you not implement Firebase Cloud Messaging?

**Answer:**

The first version focuses on in-app notifications stored in PostgreSQL and retrieved through authenticated APIs. This avoids introducing device-token management and external push-delivery infrastructure before it is required. Push notifications can be added as a separate capability later.

## Q14. What is a race condition in incident creation?

**Answer:**

Two monitoring operations could check for an active incident at nearly the same time. If both see no active incident before either inserts one, both could create an incident. The application-level check handles normal sequential processing, but stronger database-level protection or locking would be required to guarantee uniqueness under concurrency.

## Q15. How would you improve incident management for production?

**Answer:**

I would strengthen duplicate prevention at the database level, add a status-transition audit trail, implement incident escalation and assignment, introduce notification preferences and retention, and add stronger transaction guarantees between incident changes and notification creation.

---

# 30. Source Files to Review

Read these files in order.

## Incident Management

1. `entity/Incident.java`
2. `repository/IncidentRepository.java`
3. `service/IncidentService.java`
4. `controller/IncidentController.java`
5. `dto/IncidentResponse.java`

## Monitoring Integration

6. `service/MonitoringEngineService.java`

Understand where the monitoring result is passed into incident processing.

## Notification Management

7. `entity/UserNotification.java`
8. `repository/UserNotificationRepository.java`
9. `service/NotificationService.java`
10. `controller/NotificationController.java`
11. `dto/NotificationResponse.java`
12. `dto/UnreadNotificationResponse.java`

## Database

13. `src/main/resources/db/migration/V1__initial_schema.sql`

Review the `incidents` and `user_notifications` table definitions and their indexes.

---

# 31. Final Mental Model

Remember Incident Management as the operational lifecycle of a monitored API.

```text
Monitoring Result
       |
       v
IncidentService
       |
       +---------------------------+
       |                           |
       v                           v
      DOWN                         UP
       |                           |
       v                           v
Create or Update              Resolve Active
Active Incident               Incident
       |                           |
       v                           v
INCIDENT_OPENED                INCIDENT_RESOLVED
Notification                   Notification
       |                           |
       +-------------+-------------+
                     |
                     v
               UserNotification
                     |
                     v
             Notification APIs
                     |
          +----------+----------+
          |          |          |
          v          v          v
         List     Unread     Mark Read
                 Count       / Read All
```

The most important architectural distinction is:

**Monitoring results represent individual checks. Incidents represent continuous failure periods. Notifications communicate meaningful lifecycle changes to users.**

TraceNest keeps these responsibilities separate while connecting them through the monitoring and incident service layers.

---

**End of Document 08 — Incident Management and In-App Notifications**
