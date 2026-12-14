
# TraceNest Backend — Document 05
# API Monitoring Module

**Technology Stack:** Java 17, Spring Boot 4.2.0, Spring Data JPA, PostgreSQL, Apache HttpClient 5, Spring Scheduling

---

# 1. Purpose and Scope

The API Monitoring module is one of the core features of TraceNest.

Its responsibility is to continuously monitor user-configured API endpoints and determine whether they are responding successfully.

A user can:

1. Create an API monitor.
2. Configure its name, URL, HTTP method and monitoring interval.
3. View all their monitors.
4. Update or delete a monitor.
5. Trigger a manual health check.
6. View the current monitor status.
7. View monitoring statistics.
8. View recent monitoring history.

The backend also automatically checks configured monitors using a scheduled process.

When a monitor becomes unhealthy, the incident management module is triggered. When it recovers, the active incident is resolved.

## 1.1 What Problem Does This Module Solve?

Suppose a developer operates three APIs:

- Authentication API.
- Payment API.
- Order API.

The developer wants to know whether these APIs are responding successfully without manually opening each endpoint.

TraceNest periodically sends HTTP requests to these endpoints and records the results.

Example:

| API | Latest Status | Response Time |
|---|---|---:|
| Authentication API | UP | 120 ms |
| Payment API | DOWN | — |
| Order API | UP | 250 ms |

This information is stored in PostgreSQL and used by the dashboard, history and analytics modules.

---

# 2. Package and Class Structure

The API monitoring functionality is distributed across several packages.

| Package | Class | Responsibility |
|---|---|---|
| controller | ApiMonitorController | Monitor CRUD operations |
| controller | MonitoringEngineController | Manual monitoring check |
| service | ApiMonitorService | Monitor business logic |
| service | MonitoringEngineService | Executes health checks and scheduled monitoring |
| service | MonitoringStatisticsService | Calculates monitor statistics |
| entity | ApiMonitor | Stores monitor configuration and current status |
| entity | MonitoringResult | Stores individual monitoring results |
| repository | ApiMonitorRepository | Database operations for monitors |
| repository | MonitoringResultRepository | Database operations for monitoring history |
| dto | ApiMonitorRequest | Incoming monitor configuration |
| dto | Monitoring-related response DTOs | Return monitoring results and statistics |
| service | IncidentService | Creates, updates and resolves incidents |
| service | NotificationService | Creates in-app notifications |

The monitoring module is not implemented inside a single controller or service.

Each class has a focused responsibility.

## 2.1 Why Separate Monitor Management and Monitoring Execution?

Monitor management and monitoring execution are different operations.

Monitor management includes:

- Creating a monitor.
- Updating its configuration.
- Deleting it.
- Retrieving monitor details.

Monitoring execution includes:

- Making outbound HTTP requests.
- Measuring response time.
- Determining UP or DOWN.
- Saving monitoring results.
- Updating monitor status.
- Triggering incident handling.

Keeping these responsibilities separate makes the backend easier to maintain and test.

---

# 3. Database Design

The monitoring module primarily uses two database entities:

1. `ApiMonitor`
2. `MonitoringResult`

These represent two different types of information.

- `ApiMonitor` stores the configuration of an endpoint.
- `MonitoringResult` stores the result of an individual check.

## 3.1 ApiMonitor Entity

The `ApiMonitor` entity maps to:

```text
api_monitors
```

It represents an endpoint configured by a user.

Important fields include:

| Field | Purpose |
|---|---|
| id | UUID primary key |
| name | User-defined monitor name |
| url | Endpoint URL |
| method | HTTP method used for monitoring |
| intervalSeconds | Monitoring frequency |
| status | Current monitor status |
| owner | User who owns the monitor |
| createdAt | Creation timestamp |
| updatedAt | Last update timestamp |

The exact Java field names and annotations should be checked in `ApiMonitor.java`.

### Why Store Configuration Separately From Results?

Consider a monitor that has been checked 10,000 times.

The endpoint configuration does not need to be duplicated in every result record.

Instead:

- One `ApiMonitor` record stores its configuration.
- Many `MonitoringResult` records refer to that monitor.

This avoids unnecessary duplication and gives us a clean one-to-many relationship.

## 3.2 MonitoringResult Entity

The `MonitoringResult` entity maps to:

```text
monitoring_results
```

Each record represents one health-check execution.

Important fields include:

| Field | Purpose |
|---|---|
| id | UUID primary key |
| monitor | Associated API monitor |
| status | UP or DOWN |
| httpStatusCode | HTTP response status code |
| responseTimeMs | Measured response time |
| errorMessage | Failure information, when available |
| checkedAt | Time when the check occurred |

A monitor can have many monitoring results.

Conceptually:

```text
ApiMonitor
    |
    | One-to-Many
    |
    +---- MonitoringResult 1
    |
    +---- MonitoringResult 2
    |
    +---- MonitoringResult 3
    |
    +---- MonitoringResult 4
```

The relationship is represented through the monitor reference in `MonitoringResult`.

## 3.3 Why Use Separate Tables?

An alternative would be to store only the latest result inside `api_monitors`.

That would make it difficult to calculate:

- Historical uptime.
- Average response time.
- Failure frequency.
- Response-time trends.
- Incident timelines.
- Daily analytics.

Keeping results in a separate table allows TraceNest to retain historical monitoring information.

## 3.4 Why UUID Primary Keys?

TraceNest uses UUIDs for its application entities.

Advantages include:

- Unique identifiers without depending on sequential numbering.
- Easier generation across independent components.
- Less predictable public resource identifiers.
- Consistent identifier strategy across the backend.

UUIDs are not an authorization mechanism. Ownership must still be verified.

---

# 4. Monitor Request Validation

The DTO:

```text
dto/ApiMonitorRequest.java
```

represents the incoming monitor configuration.

It validates the data before the service creates or updates a monitor.

## 4.1 URL Validation

Monitor URLs must use HTTP or HTTPS.

The request DTO performs basic URL validation.

However, DTO validation is not sufficient for SSRF protection.

The actual outbound execution path also uses `UrlSafetyValidator` to validate the URL and its resolved addresses.

This separation is intentional:

- DTO validation checks whether the submitted configuration is structurally acceptable.
- URL safety validation checks whether the backend is allowed to contact the destination.

## 4.2 Supported HTTP Methods

The accepted methods are:

```text
GET
POST
PUT
PATCH
DELETE
HEAD
OPTIONS
```

The method is part of the monitor configuration.

The monitoring engine uses the configured method when making the health-check request.

## 4.3 Monitoring Interval

The accepted monitoring interval is:

| Minimum | Maximum |
|---:|---:|
| 30 seconds | 86,400 seconds |

The maximum is equivalent to 24 hours.

### Why Have a Minimum Interval?

Without a minimum interval, users could configure checks every second or even more frequently.

That could cause:

- Excessive outbound requests.
- Unnecessary server load.
- Increased database writes.
- Unwanted traffic against monitored APIs.

A minimum interval helps control resource consumption.

### Why Have a Maximum Interval?

A maximum prevents extremely large or unreasonable interval values from being stored.

It also keeps the configuration within a predictable range.

---

# 5. Monitor CRUD Operations

The main controller is:

```text
controller/ApiMonitorController.java
```

It exposes the monitor management endpoints under:

```text
/api/monitors
```

The controller delegates business operations to:

```text
service/ApiMonitorService.java
```

## 5.1 Create Monitor

```http
POST /api/monitors
```

The client sends monitor configuration.

Conceptually:

```json
{
  "name": "Authentication API",
  "url": "https://example.com/api/health",
  "method": "GET",
  "intervalSeconds": 60
}
```

The actual request DTO defines the accepted fields.

### Creation Flow

```text
Client
  |
  | POST /api/monitors
  v
ApiMonitorController
  |
  v
ApiMonitorService
  |
  +--> Validate request
  |
  +--> Obtain authenticated user
  |
  +--> Create ApiMonitor entity
  |
  +--> Set initial status UNKNOWN
  |
  +--> Associate monitor with owner
  |
  +--> Save using ApiMonitorRepository
  |
  v
Return created monitor
```

The initial status is:

```text
UNKNOWN
```

### Why UNKNOWN?

A monitor has not yet been checked when it is first created.

Marking it UP would be misleading because no successful request has been recorded.

Marking it DOWN would also be misleading because no failed request has been recorded.

Therefore, UNKNOWN is the appropriate initial state.

The API returns:

```http
201 Created
```

## 5.2 Get All Monitors

```http
GET /api/monitors
```

Returns monitors belonging to the authenticated user.

The service/repository query must be scoped by the current user's identity.

The backend must never return every user's monitors to an authenticated caller.

## 5.3 Get Monitor by ID

```http
GET /api/monitors/{monitorId}
```

Retrieves a specific monitor.

The service verifies that the requested monitor belongs to the authenticated user.

If the monitor does not exist or is not owned by the current user, the request must not expose another user's resource.

## 5.4 Update Monitor

```http
PUT /api/monitors/{monitorId}
```

The service retrieves the monitor using an owner-scoped lookup.

It updates the supported configuration fields, including:

- Name.
- URL.
- HTTP method.
- Monitoring interval.

The updated monitor is persisted through the repository.

The owner association should not be replaced with an arbitrary user ID supplied by the client.

## 5.5 Delete Monitor

```http
DELETE /api/monitors/{monitorId}
```

The service verifies ownership before deletion.

The controller returns:

```http
204 No Content
```

A successful delete does not require a response body.

### Why Does Ownership Matter for Every CRUD Operation?

Suppose User A creates a monitor.

User B obtains its UUID.

If the backend checks only the UUID, User B might be able to read, update or delete User A's monitor.

This is an IDOR-style authorization vulnerability.

TraceNest prevents this by using owner-scoped resource retrieval.

---

# 6. ApiMonitorService

`ApiMonitorService` contains the business logic for monitor management.

Its responsibilities include:

1. Creating monitors.
2. Retrieving monitors.
3. Retrieving a monitor by ID.
4. Updating monitor configuration.
5. Deleting monitors.
6. Enforcing ownership.
7. Setting the initial monitor status.

It uses:

```text
ApiMonitorRepository
```

to interact with the database.

## 6.1 Why Not Put Business Logic in the Controller?

A controller should primarily handle HTTP communication.

If monitor creation, ownership checks and update logic were implemented directly inside the controller:

- Controllers would become large.
- Business rules would be harder to reuse.
- Unit testing would become more complicated.
- Database access would become tightly coupled to HTTP handling.

The service layer avoids these problems.

## 6.2 Owner-Based Retrieval

The current authenticated user's identity is obtained through the security context.

The service then retrieves a monitor belonging to that user.

Conceptually:

```sql
SELECT *
FROM api_monitors
WHERE id = :monitorId
AND user_id = :authenticatedUserId;
```

The actual implementation uses repository methods.

This pattern is important throughout TraceNest.

---

# 7. MonitoringEngineService

This is the central execution component of the API Monitoring module.

File:

```text
service/MonitoringEngineService.java
```

Its responsibilities include:

- Executing health checks.
- Running scheduled checks.
- Performing manual checks.
- Validating outbound URLs.
- Sending HTTP requests.
- Measuring response time.
- Determining UP or DOWN status.
- Updating the monitor.
- Persisting monitoring results.
- Integrating with incident handling.

It uses the following components:

- `ApiMonitorRepository`
- `MonitoringResultRepository`
- `UrlSafetyValidator`
- Shared outbound Apache HttpClient
- Incident management services

## 7.1 Why Separate MonitoringEngineService From ApiMonitorService?

`ApiMonitorService` manages monitor configuration.

`MonitoringEngineService` executes the configured monitor.

For example:

Creating a monitor does not require sending an HTTP request immediately inside the CRUD service.

Likewise, scheduled execution should not need to know how the controller handles a POST request.

This separation keeps the architecture clean.

---

# 8. Scheduled Monitoring

TraceNest uses Spring's scheduling functionality.

The monitoring engine runs a scheduled method using:

```java
@Scheduled(fixedDelay = 10000)
```

This means the scheduler waits approximately 10 seconds after one execution completes before starting the next scheduled execution.

It is important to understand that this is the scheduler's scanning frequency, not the configured frequency of every individual monitor.

## 8.1 Why Not Check Every Monitor Every 10 Seconds?

Suppose a user configures:

| Monitor | Configured Interval |
|---|---:|
| API A | 30 seconds |
| API B | 60 seconds |
| API C | 300 seconds |

If the scheduler blindly checks every monitor every 10 seconds, it ignores the user's configured intervals.

That would create unnecessary requests.

Instead, TraceNest separates:

1. Scheduler scanning frequency.
2. Individual monitor execution frequency.

The scheduler wakes periodically and determines which monitors are due.

## 8.2 Scheduler Flow

```text
Spring Scheduler
       |
       | Every 10 seconds
       v
runScheduledChecks()
       |
       v
Load Monitors
       |
       v
For Each Monitor
       |
       v
Find Latest Monitoring Result
       |
       v
Does a Previous Result Exist?
       |
       +---- No
       |      |
       |      v
       |   Execute First Check
       |
       +---- Yes
              |
              v
       Calculate Elapsed Seconds
              |
              v
       Compare With intervalSeconds
              |
              +---- Interval Reached
              |        |
              |        v
              |    Execute Check
              |
              +---- Not Reached
                       |
                       v
                    Skip
```

## 8.3 First Check Behavior

If a monitor has no previous monitoring result, it is eligible for its first check immediately when the scheduler processes it.

This means users do not have to wait for the full configured interval before the first health check.

## 8.4 Interval Calculation

Conceptually:

```text
elapsedSeconds =
    currentTime - latestResult.checkedAt
```

The monitor is due when:

```text
elapsedSeconds >= monitor.intervalSeconds
```

The scheduler uses the latest result to determine when the monitor was last checked.

## 8.5 Why Use fixedDelay?

`fixedDelay` schedules the next execution relative to completion of the previous execution.

This avoids scheduling the next scan based only on the previous start time.

It is useful when the execution duration can vary.

However, the scheduled method should remain efficient because a long-running scan delays the next scan.

## 8.6 Important Scheduler Considerations

The current scheduler scans all configured monitors.

As the number of monitors grows, this approach may need optimization.

Potential improvements include:

- Pagination or batched monitor retrieval.
- A database query that selects only due monitors.
- Dedicated scheduled workers.
- Distributed scheduling for multiple application instances.
- Concurrency limits for outbound checks.

The current scheduler is suitable as a straightforward implementation for the project's current scale, but it should not be assumed to be a distributed scheduling system.

---

# 9. Manual Monitoring Check

TraceNest also supports a manual health check.

The controller is:

```text
controller/MonitoringEngineController.java
```

The endpoint is:

```http
POST /api/monitors/{monitorId}/check
```

This allows a user to request a check without waiting for the next scheduled execution.

## 9.1 Manual Check Flow

```text
Client
  |
  | POST /api/monitors/{monitorId}/check
  v
MonitoringEngineController
  |
  v
Verify Monitor Ownership
  |
  v
ApiMonitorService.getById()
  |
  v
MonitoringEngineService.checkNow()
  |
  v
Execute Health Check
  |
  v
Persist Result
  |
  v
Return Result
```

## 9.2 Why Verify Ownership Before Manual Execution?

A manual check triggers an outbound network request.

If ownership is not verified, a user could potentially trigger checks against another user's monitor.

The controller first retrieves the monitor through the owner-aware monitor service.

Only after successful ownership verification does it invoke the monitoring engine.

This is important because authorization should happen before a resource is used for an operation.

## 9.3 Scheduled Versus Manual Checks

| Feature | Scheduled Check | Manual Check |
|---|---|---|
| Trigger | Spring Scheduler | User API request |
| Timing | Based on configured interval | Immediately on request |
| Ownership context | Processes configured monitors | Verifies requested monitor ownership |
| Purpose | Continuous monitoring | On-demand verification |
| Execution logic | Shared engine | Shared engine |

Both paths use the monitoring execution logic.

This avoids maintaining two different implementations of health-check behavior.

---

# 10. Health Check Execution

The central execution operation is handled by the monitoring engine's check-execution logic.

Conceptually, the process is:

```text
Start Check
    |
    v
Validate Monitor URL
    |
    v
Build HTTP Request
    |
    v
Send Request Through Shared HTTP Client
    |
    v
Receive Response or Exception
    |
    v
Measure Response Time
    |
    v
Determine UP or DOWN
    |
    v
Update ApiMonitor Status
    |
    v
Save MonitoringResult
    |
    v
Handle Incident State
    |
    v
Complete Check
```

## 10.1 Revalidate the URL

The monitor URL is validated again before outbound execution.

This is important even though the DTO performed validation when the monitor was created.

Why?

Because:

- Existing database records may have been created under older validation rules.
- DNS results can change.
- A URL may be modified.
- Data may enter through another path in the future.

Security-sensitive validation should happen at the point where the application performs the outbound request.

TraceNest uses `UrlSafetyValidator` for this purpose.

## 10.2 Build the HTTP Request

The engine constructs an HTTP request using the monitor configuration.

The configured HTTP method is used.

The outbound request is executed through the shared Apache HttpClient configured in:

```text
config/OutboundHttpClientConfig.java
```

The client provides:

- Connection pooling.
- DNS validation integration.
- Connection timeout.
- Response timeout.
- Redirect disabling.
- Retry disabling.

See Document 04 for the full outbound HTTP security configuration.

## 10.3 User-Agent

The monitoring request identifies itself using:

```text
TraceNest-Monitor/1.0
```

A User-Agent helps a receiving server identify the source/type of request.

It can also help with debugging and access-log analysis.

## 10.4 Why Use a Shared HTTP Client?

Creating a new HTTP client for every health check would introduce unnecessary connection-management overhead.

The shared client allows connection reuse and centralizes timeout and security configuration.

It also ensures that monitoring and API testing use consistent outbound HTTP protections.

---

# 11. Response Time Measurement

Response time is an important monitoring metric.

TraceNest measures request duration using:

```java
System.nanoTime()
```

Conceptually:

```java
long start = System.nanoTime();

// Execute HTTP request

long duration = System.nanoTime() - start;

long responseTimeMs =
    TimeUnit.NANOSECONDS.toMillis(duration);
```

The actual implementation should be reviewed in `MonitoringEngineService.java`.

## 11.1 Why System.nanoTime()?

Java provides two commonly used time APIs:

| API | Purpose |
|---|---|
| System.currentTimeMillis() | Wall-clock time |
| System.nanoTime() | Elapsed-time measurement |

`System.nanoTime()` is appropriate for measuring duration.

It is not affected by ordinary wall-clock adjustments in the same way as wall-clock time.

## 11.2 What Does Response Time Represent?

The measured duration represents the elapsed time around the outbound request execution.

It can include:

- Connection acquisition.
- Network communication.
- Server processing.
- Response reception.
- HTTP client processing.

It should not automatically be described as pure server processing time.

## 11.3 Response Time Units

The result is stored in milliseconds.

Example:

```text
120 ms
250 ms
1800 ms
```

Milliseconds make the metric easy to display and compare.

---

# 12. UP and DOWN Status Determination

After receiving the HTTP response, the engine determines the health status.

The current rule is:

| HTTP Status | Monitor Status |
|---|---|
| 2xx | UP |
| 3xx | UP |
| 4xx | DOWN |
| 5xx | DOWN |
| Request timeout | DOWN |
| I/O failure | DOWN |
| Other execution exception | DOWN |

The current implementation treats HTTP 2xx and 3xx responses as UP.

This is a deliberate health-check policy.

## 12.1 Why Treat 3xx as UP?

A 3xx response indicates that the server responded with a redirection status.

It is not automatically proof that the endpoint is unavailable.

TraceNest disables automatic redirect following, so it evaluates the response returned by the configured URL rather than silently following another destination.

## 12.2 Why Treat 4xx as DOWN?

A 4xx response indicates that the server received the request but returned a client-error status.

For a general availability monitor, this is treated as a failed health check.

However, this is a policy decision.

Some APIs may intentionally return 401 or 403 when accessed without credentials. In such cases, a future monitoring feature could allow expected status codes or custom success conditions.

## 12.3 Why Treat 5xx as DOWN?

A 5xx response indicates a server-side error.

This usually means the endpoint did not complete the request successfully.

Therefore, it is treated as DOWN.

## 12.4 Why Are Exceptions DOWN?

If the backend cannot successfully complete the HTTP request, the monitor should not report UP.

Examples:

- Connection timeout.
- DNS resolution failure.
- Connection refused.
- Socket timeout.
- Network I/O failure.
- Interrupted execution.
- Other execution exceptions.

These failures result in a DOWN monitoring result.

---

# 13. Error Handling

The monitoring engine handles execution failures and records failure information.

Examples include:

| Failure | Expected Result |
|---|---|
| DNS failure | DOWN |
| Connection refused | DOWN |
| Connection timeout | DOWN |
| Response timeout | DOWN |
| Network I/O failure | DOWN |
| Interrupted request | DOWN |
| Invalid/unsafe URL | DOWN |
| HTTP 500 | DOWN |

The error message is stored in the monitoring result when available.

The implementation limits stored error text to 1,000 characters.

## 13.1 Why Limit Error Messages?

External exceptions can contain long messages.

Persisting unlimited error text could:

- Increase database storage.
- Produce unnecessarily large API responses.
- Make dashboard output difficult to read.
- Store excessive external response details.

A 1,000-character cap keeps the stored error information bounded.

## 13.2 Why Not Return Raw Exception Details to the Client?

Internal exception messages may reveal:

- Internal hostnames.
- Network configuration.
- Infrastructure details.
- Library implementation details.

The backend should expose useful, controlled error information rather than leaking internal implementation details.

Detailed diagnostics should be handled through appropriately protected logs.

---

# 14. Persisting Monitoring Results

After each check, the engine updates the monitor and stores a monitoring result.

Two persistence operations are important.

## 14.1 Update ApiMonitor

The monitor's current status is updated.

For example:

```text
Previous Status: UP
New Status: DOWN
```

This allows the dashboard to display the latest status without recalculating it from the full history every time.

## 14.2 Insert MonitoringResult

A new result is created for every completed health-check attempt.

It contains information such as:

- Monitor reference.
- UP or DOWN status.
- HTTP status code, when available.
- Response time.
- Error message, when available.
- Check timestamp.

The result is persisted using:

```text
MonitoringResultRepository
```

## 14.3 Why Store Both Current Status and History?

The monitor entity provides a convenient current state.

The result table provides historical records.

This design supports two different query patterns:

**Current state:**

Retrieve the monitor and display its latest status.

**Historical state:**

Retrieve previous monitoring results for charts, reports and incident analysis.

This avoids repeatedly scanning the entire history just to display the current monitor state.

---

# 15. Monitoring History

TraceNest exposes monitoring history through:

```http
GET /api/monitors/{monitorId}/history
```

The history operation first verifies monitor ownership using:

```text
ApiMonitorService.getById()
```

After ownership verification, it retrieves recent monitoring results.

## 15.1 Repository Query

The repository uses a bounded query equivalent to:

```java
findTop20ByMonitor_IdOrderByCheckedAtDesc(...)
```

This returns the latest 20 results for a monitor, ordered by check time descending.

## 15.2 Why Only the Latest 20?

A monitor may accumulate thousands of results.

Returning all historical records on every request would be inefficient.

It could lead to:

- Larger database responses.
- More memory consumption.
- Slower API requests.
- Unnecessary network traffic.

A bounded history response keeps the endpoint predictable.

If a larger historical view is needed later, pagination or date-based filtering can be introduced.

## 15.3 History Response Information

The response maps relevant monitoring result fields, including:

- Status.
- HTTP status code.
- Response time.
- Error information.
- Check timestamp.

The history endpoint is owner-protected.

---

# 16. Monitoring Statistics

TraceNest provides monitoring statistics through:

```text
service/MonitoringStatisticsService.java
```

The service calculates summary information for a monitor.

It verifies monitor ownership through:

```text
ApiMonitorService.getById()
```

This prevents a user from requesting statistics for another user's monitor.

## 16.1 Statistics Calculated

The service calculates:

- Total checks.
- Successful checks.
- Failed checks.
- Uptime percentage.
- Average response time.
- Last checked timestamp.

## 16.2 Total Checks

Total checks represent the number of monitoring results included in the calculation.

Conceptually:

```text
totalChecks = successfulChecks + failedChecks
```

## 16.3 Uptime Percentage

The current calculation is:

```text
uptimePercentage =
    (successfulChecks * 100.0) / totalChecks
```

The result is rounded to two decimal places.

Example:

```text
Total Checks      = 100
Successful Checks = 95
Failed Checks     = 5

Uptime = (95 * 100) / 100

Uptime = 95.00%
```

## 16.4 Why Use Double Arithmetic?

Integer division would lose decimal precision.

For example:

```text
95 / 100 = 0
```

when calculated using integer division.

Using floating-point arithmetic preserves the decimal result.

## 16.5 Zero-Check Case

If a monitor has never been checked, the total check count is zero.

The service must handle this case without dividing by zero.

The result should represent that no uptime measurement is available yet rather than incorrectly reporting a measured 0% uptime.

## 16.6 Average Response Time

Average response time is calculated from the available monitoring results.

Conceptually:

```text
averageResponseTime =
    sum(responseTimeMs) / numberOfIncludedResults
```

The exact treatment of failed results should be interpreted from the implementation.

A response time of zero or a missing response time should not automatically be treated as a successful response.

## 16.7 Last Checked

The last-checked value represents the timestamp of the latest monitoring result.

It helps the dashboard distinguish a recently checked monitor from one that has not been checked recently.

## 16.8 Important Uptime Interpretation

The uptime calculation is based on recorded monitoring checks.

It is not necessarily the same as infrastructure uptime calculated from continuous wall-clock availability.

For example, a monitor checked once per minute can miss a failure that occurs and recovers between two checks.

This is an important distinction when explaining monitoring metrics.

---

# 17. Incident Management Integration

The API Monitoring module integrates with the Incident Management module.

A monitoring failure is not just stored as a DOWN result.

It can also trigger an incident.

The incident service is responsible for incident lifecycle management.

## 17.1 When Is an Incident Created?

When a monitor transitions into a failed state, TraceNest creates an incident.

Conceptually:

```text
Monitor Status: UP
       |
       v
Health Check Fails
       |
       v
Monitoring Result: DOWN
       |
       v
Incident Service
       |
       v
Create Incident
```

## 17.2 Why Not Create an Incident for Every Failed Check?

Imagine an API remains unavailable for 10 minutes.

The scheduler checks it repeatedly.

If every failed check created a new incident, the user could receive many duplicate incidents for one continuous outage.

That would make the incident list noisy and difficult to understand.

Instead, TraceNest checks for an existing active incident.

If one already exists, it updates the existing incident rather than creating another one.

## 17.3 Active Incident Behavior

The intended lifecycle is:

```text
Monitor UP
    |
    v
First Failed Check
    |
    v
Create Incident
    |
    v
Further Failed Checks
    |
    v
Update Existing Active Incident
    |
    v
No Duplicate Incident
```

This keeps one continuous outage represented by one active incident.

## 17.4 Incident Resolution

When a later monitoring check succeeds, the incident service resolves the active incident.

```text
Monitor DOWN
    |
    v
Successful Health Check
    |
    v
Monitoring Result: UP
    |
    v
Incident Service
    |
    v
Resolve Active Incident
```

This allows TraceNest to track both the start and recovery of an outage.

## 17.5 Why Keep Incident Logic Outside MonitoringEngineService?

MonitoringEngineService should focus on executing checks and producing monitoring results.

IncidentService owns incident-specific business rules.

This separation allows incident lifecycle behavior to evolve independently from the HTTP execution mechanism.

For example, future incident functionality might include:

- Acknowledgement.
- Manual resolution.
- Severity.
- Escalation.
- Notification preferences.

The monitoring engine should not need to implement all those rules itself.

---

# 18. Notification Integration

TraceNest also creates in-app notifications when incidents are opened or resolved.

The monitoring flow therefore connects to two additional services:

- IncidentService.
- NotificationService.

Conceptually:

```text
MonitoringEngineService
        |
        v
Health Check Result
        |
        +---- DOWN
        |       |
        |       v
        |   IncidentService
        |       |
        |       v
        |   Create/Update Incident
        |       |
        |       v
        |   NotificationService
        |       |
        |       v
        |   Incident Opened Notification
        |
        +---- UP
                |
                v
            IncidentService
                |
                v
            Resolve Active Incident
                |
                v
            NotificationService
                |
                v
            Incident Resolved Notification
```

## 18.1 Why In-App Notifications?

TraceNest currently uses database-backed in-app notifications.

This avoids requiring a separate push-notification provider for the current implementation.

Users can retrieve notifications through the backend.

The notification module supports operations such as:

- Listing recent notifications.
- Retrieving unread count.
- Marking one notification as read.
- Marking all notifications as read.

The monitoring module does not directly implement these notification operations.

It delegates notification creation to the notification service.

## 18.2 Why Not Implement Push Notifications Now?

External push services introduce additional infrastructure and configuration.

The current project keeps notification delivery simple and database-backed.

Push notifications can be considered separately if the product requires real-time delivery in the future.

---

# 19. Repository Responsibilities

The monitoring module uses two repositories.

## 19.1 ApiMonitorRepository

Responsible for database operations involving monitor configuration.

Typical responsibilities:

- Save monitor.
- Find monitor by ID.
- Retrieve monitors for an owner.
- Update monitor.
- Delete monitor.
- Retrieve monitors for scheduled processing.

The repository abstracts database access from the service layer.

## 19.2 MonitoringResultRepository

Responsible for monitoring result persistence and retrieval.

Important query behavior includes retrieving the latest result for a monitor and retrieving the latest 20 results ordered by `checkedAt`.

The bounded history query avoids loading unlimited records.

## 19.3 Why Use Spring Data JPA?

Spring Data JPA provides repository abstractions that reduce boilerplate database access code.

For example:

```java
public interface MonitoringResultRepository
        extends JpaRepository<MonitoringResult, UUID> {
}
```

This gives access to common CRUD operations without writing implementations manually.

Derived query methods can express common filters and ordering rules.

For more complex queries, explicit JPQL or native SQL can be used.

---

# 20. Important Design Decisions

| Decision | Reason |
|---|---|
| Separate ApiMonitor and MonitoringResult entities | Separates configuration from historical execution data |
| Initial status UNKNOWN | No health check has occurred yet |
| Configurable monitoring interval | Users control check frequency |
| Minimum interval of 30 seconds | Prevents excessive request frequency |
| Maximum interval of 24 hours | Keeps configuration within a bounded range |
| Spring Scheduler | Runs checks without requiring user requests |
| fixedDelay of 10 seconds | Periodically scans for monitors that are due |
| Manual check endpoint | Allows on-demand verification |
| Shared Apache HttpClient | Centralizes outbound HTTP configuration and connection pooling |
| System.nanoTime() | Measures elapsed request duration |
| UP for 2xx and 3xx | Current health-check success policy |
| DOWN for 4xx, 5xx and execution failures | Treats unsuccessful requests as failed checks |
| 1,000-character error limit | Keeps stored error information bounded |
| Latest 20 history records | Avoids unbounded history responses |
| Owner-scoped queries | Prevents cross-user access |
| IncidentService integration | Keeps incident lifecycle logic separate |
| NotificationService integration | Keeps notification logic separate |

---

# 21. Important Limitations and Edge Cases

The current implementation is a strong project foundation, but several production considerations should be understood.

## 21.1 Scheduler Scalability

The scheduler scans configured monitors.

As the number of monitors increases, loading and examining every monitor repeatedly may become inefficient.

Future improvements could include selecting only due monitors through a database query.

## 21.2 Multiple Backend Instances

The current scheduler should not be assumed to provide distributed coordination.

If multiple application instances run the same scheduled method, they may independently process the same monitor.

That could produce duplicate checks and duplicate result records.

A production multi-instance design may need:

- Distributed locks.
- A database claim/lease mechanism.
- A dedicated job scheduler.
- A queue-based worker architecture.

## 21.3 Concurrent Manual and Scheduled Checks

A manual check and a scheduled check could potentially execute for the same monitor around the same time.

This can result in multiple monitoring results close together.

A future implementation could introduce per-monitor execution coordination if this becomes a problem.

## 21.4 Incident Race Conditions

If multiple checks for the same monitor execute concurrently, incident creation and resolution must be protected against duplicate or conflicting state transitions.

The current incident logic prevents normal repeated failures from creating duplicate active incidents.

For a multi-instance production environment, database-level concurrency protection should also be considered.

## 21.5 3xx Success Policy

A 3xx response is currently considered UP.

Some APIs may require a stricter policy.

A future feature could allow users to configure expected status codes.

## 21.6 4xx Success Policy

Some APIs intentionally return 401 or 403 for unauthenticated requests.

The current general policy treats those responses as DOWN.

A future monitoring configuration could support:

- Custom headers.
- Authentication.
- Expected HTTP status codes.
- Expected response body.
- Custom health-check conditions.

## 21.7 HTTP Method Limitations

The monitor supports multiple HTTP methods.

However, a production monitoring product may eventually need additional configuration for:

- Request headers.
- Request bodies.
- Authentication credentials.
- Expected response content.
- Query parameters.

Sensitive configuration must be stored and handled securely.

## 21.8 Monitoring Interval Accuracy

The scheduler scans periodically, and individual checks take time to execute.

Therefore, a monitor configured for 30 seconds is not guaranteed to execute at exactly 30-second intervals.

Actual execution timing depends on scheduler scanning, request duration and system load.

## 21.9 Retention and Database Growth

Monitoring results accumulate over time.

A production system should eventually define a retention policy.

Possible approaches:

- Keep detailed results for a fixed number of days.
- Aggregate older results into hourly or daily statistics.
- Delete expired detailed records.
- Archive older monitoring history.

Retention should be designed carefully because analytics and incident investigations may depend on historical records.

---

# 22. Testing Checklist

Use this checklist when modifying the monitoring module.

## 22.1 Monitor CRUD

- [ ] Create a monitor with a valid HTTP URL.
- [ ] Create a monitor with a valid HTTPS URL.
- [ ] Confirm initial status is UNKNOWN.
- [ ] Reject unsupported URL schemes.
- [ ] Reject invalid HTTP methods.
- [ ] Reject intervals below 30 seconds.
- [ ] Reject intervals above 86,400 seconds.
- [ ] Retrieve all monitors for the authenticated user.
- [ ] Retrieve a monitor by ID.
- [ ] Update monitor name.
- [ ] Update monitor URL.
- [ ] Update monitor method.
- [ ] Update monitor interval.
- [ ] Delete a monitor.
- [ ] Confirm another user cannot access or modify the monitor.

## 22.2 Manual Checks

- [ ] Trigger a manual check.
- [ ] Confirm the monitor ownership is verified.
- [ ] Confirm the URL is revalidated before execution.
- [ ] Confirm a successful response produces UP.
- [ ] Confirm a 4xx response produces DOWN.
- [ ] Confirm a 5xx response produces DOWN.
- [ ] Confirm connection failures produce DOWN.
- [ ] Confirm response time is recorded.
- [ ] Confirm a MonitoringResult is persisted.

## 22.3 Scheduled Checks

- [ ] Confirm the scheduler executes.
- [ ] Confirm monitors without previous results are checked.
- [ ] Confirm a monitor is not checked before its interval is reached.
- [ ] Confirm a monitor becomes eligible after its interval.
- [ ] Confirm different monitors can have different intervals.
- [ ] Confirm one monitor's failure does not prevent other monitors from being processed.

## 22.4 Monitoring History

- [ ] Retrieve history for an owned monitor.
- [ ] Confirm results are ordered newest first.
- [ ] Confirm no more than 20 results are returned.
- [ ] Confirm another user cannot retrieve the history.
- [ ] Confirm error information is bounded.

## 22.5 Monitoring Statistics

- [ ] Confirm total check count.
- [ ] Confirm successful check count.
- [ ] Confirm failed check count.
- [ ] Verify uptime percentage.
- [ ] Verify rounding to two decimal places.
- [ ] Verify average response time.
- [ ] Verify last checked timestamp.
- [ ] Verify behavior when no checks exist.

## 22.6 Incident Integration

- [ ] First failed check creates an incident.
- [ ] Repeated failed checks do not create duplicate active incidents.
- [ ] Repeated failures update the active incident as designed.
- [ ] A successful check resolves the active incident.
- [ ] A subsequent outage can create a new incident.

## 22.7 Notification Integration

- [ ] Incident opening creates an in-app notification.
- [ ] Incident resolution creates an in-app notification.
- [ ] Notifications belong to the correct user.
- [ ] Notification listing works.
- [ ] Unread count works.
- [ ] Mark-one-as-read works.
- [ ] Mark-all-as-read works.

---

# 23. Interview-Ready Questions and Answers

## Q1. Explain the API Monitoring module architecture.

**Answer:**

The API Monitoring module is responsible for managing endpoint configurations and periodically checking their health. ApiMonitor stores the endpoint configuration, while MonitoringResult stores each individual execution result. ApiMonitorService handles monitor CRUD operations and ownership. MonitoringEngineService executes HTTP checks and updates results. A Spring scheduled method periodically scans monitors and executes checks when their configured intervals are reached. Failed checks also integrate with incident management and in-app notifications.

## Q2. Why did you create separate ApiMonitor and MonitoringResult entities?

**Answer:**

ApiMonitor represents configuration, whereas MonitoringResult represents historical execution data. One monitor can have thousands of results. Separating them avoids duplicating configuration and allows us to calculate uptime, response-time trends and failure history efficiently.

## Q3. How does scheduled monitoring work?

**Answer:**

We use Spring Scheduling with a fixed delay of 10 seconds. The scheduler periodically loads monitors and checks their latest monitoring result. If no result exists, the monitor is eligible for its first check. Otherwise, the scheduler compares the elapsed time since the latest check with the monitor's configured interval. It executes only monitors that are due.

## Q4. Is the scheduler's 10-second delay the same as the monitor interval?

**Answer:**

No. The 10-second fixed delay controls how frequently the scheduler scans for due monitors. Each monitor has its own configured interval, which determines when it becomes eligible for another health check.

## Q5. Why use fixedDelay instead of fixedRate?

**Answer:**

With fixedDelay, the next scheduled execution is measured after the previous execution completes. This is useful when execution duration varies. It avoids scheduling the next scan solely based on the previous start time.

## Q6. How do you measure API response time?

**Answer:**

We use System.nanoTime() before and after the outbound HTTP request. The difference is converted from nanoseconds to milliseconds. This is appropriate because nanoTime is designed for elapsed-time measurement and is not intended to represent wall-clock time.

## Q7. How do you decide whether an API is UP or DOWN?

**Answer:**

The current policy treats HTTP 2xx and 3xx responses as UP. HTTP 4xx and 5xx responses are DOWN. Connection failures, timeouts, DNS failures and other execution exceptions are also recorded as DOWN.

## Q8. Why do you consider 3xx responses UP?

**Answer:**

A 3xx response means the server responded with a redirection status. It does not necessarily mean the endpoint is unavailable. We disable automatic redirects, so the monitoring engine evaluates the response from the configured endpoint rather than silently following another destination.

## Q9. Why do you use the same HTTP client for monitoring and API testing?

**Answer:**

We use a shared Apache HttpClient so that outbound operations have centralized connection pooling, timeouts, DNS validation and redirect behavior. This avoids creating separate HTTP clients with potentially inconsistent security settings.

## Q10. Why do you validate URLs again during execution?

**Answer:**

Basic DTO validation happens when a monitor is created or updated, but the execution path must enforce outbound security at the moment the server makes the request. DNS results can change, and existing records may have been created under older validation rules. Therefore, we revalidate the URL before contacting it.

## Q11. What happens when a monitored API becomes unavailable?

**Answer:**

The monitoring engine records a DOWN result and updates the monitor's status. It then integrates with IncidentService. If there is no active incident, a new incident is created. If an active incident already exists, it is updated rather than creating a duplicate. An in-app notification is also created when the incident opens.

## Q12. How do you prevent duplicate incidents?

**Answer:**

Before creating a new incident for a failed monitor, the incident logic checks whether an active incident already exists for that monitor. Repeated failed checks update the existing incident instead of creating a new incident for every failure.

## Q13. How does incident resolution work?

**Answer:**

When a later health check succeeds, the monitoring engine records an UP result. IncidentService checks for an active incident and resolves it. The notification service then creates an in-app resolution notification.

## Q14. Why do you store the latest status in ApiMonitor if you already have MonitoringResult?

**Answer:**

The monitor's current status is useful for dashboard and list queries. Without it, we would need to retrieve the latest result for every monitor just to display its current state. MonitoringResult is retained for historical analysis, while ApiMonitor provides convenient current state.

## Q15. Why return only the latest 20 history records?

**Answer:**

Monitoring results can grow indefinitely. Returning every record would increase database work, response size and memory consumption. The current endpoint retrieves only the latest 20 results. Pagination or date-based filtering can be introduced when users need deeper history.

## Q16. How do you calculate uptime?

**Answer:**

We calculate uptime as successful checks multiplied by 100 divided by total checks. The result is rounded to two decimal places. We also handle the zero-check case to avoid division by zero. This represents the ratio of successful recorded checks, not necessarily exact continuous wall-clock availability.

## Q17. What happens if a monitor has never been checked?

**Answer:**

Its initial status is UNKNOWN. The scheduler considers a monitor without a previous result eligible for its first check. We do not mark it UP or DOWN before collecting actual monitoring data.

## Q18. What are the limitations of the current scheduler?

**Answer:**

The scheduler scans all monitors and runs within the application process. As the number of monitors grows, this may become inefficient. If multiple backend instances are deployed, each instance could process the same monitor. I would introduce due-monitor queries, distributed locks or a queue-based worker architecture for larger-scale deployment.

## Q19. What is the difference between manual and scheduled checks?

**Answer:**

A scheduled check runs automatically when the configured interval has elapsed. A manual check is triggered by a user through the check endpoint. Both use the same monitoring execution logic, but the manual path verifies ownership of the requested monitor before executing it.

## Q20. What would you improve in this module for production?

**Answer:**

I would introduce distributed scheduling or worker coordination, pagination for larger monitor lists, monitoring-result retention, configurable expected HTTP status codes, request authentication and headers, concurrency limits, and stronger coordination around incident state transitions. I would also add database-level protection against duplicate active incidents in a multi-instance deployment.

---

# 24. Source Files to Review

Read the implementation in this order:

1. `entity/ApiMonitor.java`
2. `entity/MonitoringResult.java`
3. `dto/ApiMonitorRequest.java`
4. `controller/ApiMonitorController.java`
5. `service/ApiMonitorService.java`
6. `repository/ApiMonitorRepository.java`
7. `controller/MonitoringEngineController.java`
8. `service/MonitoringEngineService.java`
9. `repository/MonitoringResultRepository.java`
10. `service/MonitoringStatisticsService.java`
11. `service/IncidentService.java`
12. `service/NotificationService.java`
13. `security/UrlSafetyValidator.java`
14. `security/ValidatedDnsResolver.java`
15. `config/OutboundHttpClientConfig.java`

Also review:

- `src/main/resources/application.properties`
- `src/main/resources/db/migration/V1__initial_schema.sql`

These files contain the monitoring configuration, persistence schema and relevant outbound HTTP settings.

---

# 25. Final Mental Model

Remember the API Monitoring module as five connected responsibilities:

## 1. Configure

`ApiMonitorController` + `ApiMonitorService`

Create, update, retrieve and delete monitor configurations.

## 2. Schedule

`MonitoringEngineService` + Spring Scheduler

Determine which monitors are due for execution.

## 3. Execute

`MonitoringEngineService` + Apache HttpClient

Validate URLs, send HTTP requests and measure response time.

## 4. Record

`MonitoringResultRepository` + `ApiMonitorRepository`

Persist individual results and update the current monitor status.

## 5. Respond to Failures

`IncidentService` + `NotificationService`

Create or update incidents, resolve them after recovery and notify users.

The overall flow is:

```text
Monitor Configuration
        |
        v
Scheduled or Manual Trigger
        |
        v
URL Validation
        |
        v
Outbound HTTP Request
        |
        v
UP or DOWN
        |
        v
Persist Monitoring Result
        |
        v
Update Current Monitor Status
        |
        v
Incident Management
        |
        v
In-App Notification
```

This is the foundation of TraceNest's API health monitoring functionality.

---

**End of Document 05 — API Monitoring Module**
