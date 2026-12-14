
# TraceNest Backend — Document 06
# Webhook Inspector and Replay

**Technology Stack:** Java 17, Spring Boot 4.2.0, Spring Data JPA, PostgreSQL, Jackson, Java HttpClient, Apache HttpClient for shared outbound operations, JWT Authentication

---

# 1. Purpose and Scope

The Webhook Inspector module allows developers to receive, inspect, store, analyze and replay webhook events.

Webhooks are HTTP requests sent by an external system when an event occurs.

For example, an e-commerce platform might send a webhook when:

- A payment succeeds.
- An order is created.
- A customer is registered.
- A subscription is cancelled.

Normally, a developer needs to expose a publicly accessible endpoint to receive these requests.

During development, debugging webhook integrations can be difficult because:

- The developer may not know whether the external system sent the request.
- The payload may be incorrect.
- Headers may be missing.
- The receiving application may not be running.
- The event may need to be tested again.
- The developer may need to forward the same event to another destination.

TraceNest provides a central place to inspect and replay these events.

## 1.1 What Does This Module Provide?

The module supports:

1. Creating webhook endpoints.
2. Generating unique public receiver URLs.
3. Activating and deactivating endpoints.
4. Receiving webhook requests from external systems.
5. Persisting webhook payloads and request metadata.
6. Listing recent webhook events.
7. Viewing individual event details.
8. Viewing endpoint-specific analytics.
9. Viewing global webhook analytics.
10. Replaying previously received webhook events.
11. Viewing replay history.

## 1.2 Example Scenario

Suppose a developer integrates a payment provider.

The payment provider sends:

```http
POST /api/webhooks/{token}
Content-Type: application/json
```

With a payload:

```json
{
  "event": "payment.success",
  "paymentId": "PAY-1001",
  "amount": 1500
}
```

TraceNest receives the request and stores:

- HTTP method.
- Request headers.
- Content type.
- Request payload.
- Source IP.
- Received timestamp.
- Associated webhook endpoint.

The developer can open TraceNest, inspect the event and replay it to another destination URL.

---

# 2. Architecture and Package Structure

The webhook functionality is divided into multiple components.

| Package | Class | Responsibility |
|---|---|---|
| controller | WebhookEndpointController | Endpoint management |
| controller | WebhookReceiverController | Public webhook receiver |
| controller | WebhookEventController | Event listing and details |
| controller | WebhookAnalyticsController | Webhook analytics |
| controller | WebhookReplayController | Replay operations |
| service | WebhookEndpointService | Endpoint creation and management |
| service | WebhookEventService | Event retrieval and processing |
| service | WebhookAnalyticsService | Analytics calculations |
| service | WebhookReplayService | Replays previously received events |
| entity | WebhookEndpoint | Stores endpoint configuration |
| entity | WebhookEvent | Stores received webhook events |
| entity | WebhookReplay | Stores replay execution history |
| repository | WebhookEndpointRepository | Endpoint database operations |
| repository | WebhookEventRepository | Event database operations |
| repository | WebhookReplayRepository | Replay database operations |
| projection | WebhookHourlyStatsProjection | Hourly analytics query results |
| dto | WebhookEventSummaryResponse | Event summary response |
| dto | WebhookEventDetailResponse | Detailed event response |
| dto | WebhookReplayRequest | Replay request |
| dto | WebhookReplayResponse | Replay response |
| dto | WebhookAnalyticsResponse | Analytics response |

The actual implementation separates endpoint management, event reception, event inspection, analytics and replay.

## 2.1 Why Separate These Responsibilities?

Receiving a webhook and replaying a webhook are different operations.

Receiving a webhook involves:

- Identifying the endpoint.
- Validating its token.
- Reading the incoming request.
- Persisting the event.

Replaying a webhook involves:

- Retrieving an existing event.
- Verifying event ownership.
- Validating the destination URL.
- Reconstructing an outbound request.
- Sending the request.
- Persisting the replay result.

Analytics involves database aggregation rather than HTTP request execution.

Separating these responsibilities makes each component easier to understand and maintain.

---

# 3. Database Design

The webhook module primarily uses three entities:

1. WebhookEndpoint
2. WebhookEvent
3. WebhookReplay

Their relationships are:

```text
UserAccount
    |
    | One-to-Many
    |
WebhookEndpoint
    |
    | One-to-Many
    |
WebhookEvent
    |
    | One-to-Many
    |
WebhookReplay
```

## 3.1 WebhookEndpoint Entity

The entity maps to:

```text
webhook_endpoints
```

It stores the configuration of a webhook receiver.

Important fields include:

| Field | Purpose |
|---|---|
| id | UUID primary key |
| owner | User who owns the endpoint |
| name | User-defined endpoint name |
| tokenHash | SHA-256 hash of the receiver token |
| active | Whether the endpoint accepts incoming webhooks |
| createdAt | Endpoint creation timestamp |

The endpoint is associated with a `UserAccount`.

This association is important because endpoint management is user-specific.

### Why Store a Token Hash Instead of the Raw Token?

The receiver token is used as a credential.

If the raw token were stored directly in the database, anyone who obtained database access could potentially use it to send requests to the endpoint.

Instead, TraceNest stores a SHA-256 hash of the token.

The raw token is returned when the endpoint is created, while the database stores its hash.

When an incoming request arrives:

1. TraceNest receives the token from the URL.
2. It calculates the SHA-256 hash.
3. It looks up the endpoint using that hash.
4. It verifies that the endpoint is active.

This means the database does not need to retain the original token.

### Why SHA-256?

SHA-256 is a cryptographic hash function that produces a fixed-length digest.

It is suitable for verifying a high-entropy random token.

This is different from password storage.

Passwords are usually low-entropy human-selected values, so they require slow password hashing algorithms such as BCrypt or Argon2id.

Webhook tokens are randomly generated credentials with high entropy, so a cryptographic hash such as SHA-256 is appropriate for lookup.

## 3.2 WebhookEvent Entity

The entity maps to:

```text
webhook_events
```

It stores individual incoming webhook requests.

Important information includes:

| Field | Purpose |
|---|---|
| id | UUID primary key |
| endpoint | Associated webhook endpoint |
| method | Incoming HTTP method |
| headersJson | Incoming request headers stored as JSON text |
| payload | Incoming request body |
| contentType | Incoming content type |
| sourceIp | Source IP address |
| receivedAt | Time the event was received |

The event is associated with a `WebhookEndpoint`.

One endpoint can receive many events.

### Why Store Headers as JSON?

HTTP requests contain multiple headers.

Storing every header as a separate database column would not be practical because header names vary between requests.

Instead, TraceNest stores the headers in JSON text.

When event details are requested, Jackson's `ObjectMapper` parses the stored JSON into a map.

This allows the response to represent headers dynamically.

### Why Store the Original Payload?

The payload is the actual data sent by the external system.

It is essential for:

- Debugging integrations.
- Understanding failed requests.
- Inspecting event structure.
- Replaying the original request.
- Comparing events.

The payload is retained as text rather than being converted into a fixed Java DTO because different external systems can send different JSON structures.

This provides flexibility for a webhook inspection product.

## 3.3 WebhookReplay Entity

The entity maps to:

```text
webhook_replays
```

It stores each attempt to replay a previously received event.

Important information includes:

| Field | Purpose |
|---|---|
| id | UUID primary key |
| event | Original webhook event |
| destinationUrl | URL used for replay |
| status | SUCCESS or FAILED |
| responseStatusCode | HTTP status returned by destination |
| responseTimeMs | Replay response time |
| errorMessage | Failure information |
| replayedAt | Replay timestamp |

One webhook event can have multiple replay records.

### Why Keep Replay Records Separately?

Suppose a developer replays one event five times.

Each replay may produce a different result.

If replay information were stored directly in `WebhookEvent`, every new attempt would overwrite the previous one.

A separate `WebhookReplay` entity preserves the full replay history.

---

# 4. Webhook Endpoint Management

The endpoint management functionality is handled by:

```text
WebhookEndpointController
WebhookEndpointService
WebhookEndpointRepository
```

The endpoint management base path is:

```text
/api/webhook-endpoints
```

These operations require JWT authentication.

## 4.1 Create Webhook Endpoint

```http
POST /api/webhook-endpoints
```

A user creates an endpoint by providing its name.

The service generates a unique random receiver token.

The token is URL-safe and generated from 32 bytes of randomness.

The service then:

1. Generates the raw token.
2. Calculates its SHA-256 hash.
3. Creates a WebhookEndpoint entity.
4. Associates it with the authenticated user.
5. Sets the endpoint as active.
6. Stores the token hash.
7. Saves the endpoint.
8. Returns the endpoint information and receiver URL.

The receiver URL is built using:

```properties
tracenest.webhook.base-url=${WEBHOOK_BASE_URL:http://localhost:8080/api/webhooks/}
```

The raw token is included in the generated receiver URL.

### Why Generate a Random Token?

A predictable endpoint identifier would be easier to guess.

A randomly generated token provides a high-entropy credential that is difficult to guess.

The token also allows the public receiver to identify the endpoint without requiring a JWT from the external webhook provider.

### Why Return the Raw Token Only During Creation?

TraceNest stores only the token hash.

It cannot retrieve the original token from the hash.

Returning the receiver URL at creation gives the user the information needed to configure the external provider.

The raw token should be treated as a secret.

## 4.2 Get All Webhook Endpoints

```http
GET /api/webhook-endpoints
```

Returns endpoints belonging to the authenticated user.

The repository uses an owner-scoped query equivalent to:

```java
findAllByOwner_IdOrderByCreatedAtDesc(ownerId)
```

This returns the user's endpoints ordered by creation time, newest first.

## 4.3 Get Endpoint by ID

```http
GET /api/webhook-endpoints/{endpointId}
```

The service retrieves the endpoint using an owner-scoped lookup.

The repository method is:

```java
findByIdAndOwner_Id(endpointId, ownerId)
```

This prevents one user from retrieving another user's endpoint.

## 4.4 Activate or Deactivate Endpoint

The endpoint supports an active/inactive state.

When inactive, the public receiver must not accept new events for that endpoint.

The public token lookup checks the endpoint's active state.

This gives users a way to temporarily disable a receiver without deleting its configuration.

## 4.5 Ownership Design

The endpoint is associated with the authenticated user.

Private operations use the authenticated user's UUID.

The public receiver is different: it uses the token to identify the endpoint because external webhook providers do not have TraceNest JWT credentials.

This distinction is central to the security design.

---

# 5. Public Webhook Receiver

The public receiver is the entry point for incoming webhook requests.

Controller:

```text
WebhookReceiverController
```

The receiver URL uses the configured base URL and the generated endpoint token.

Conceptually:

```http
POST /api/webhooks/{token}
```

The public receiver supports the configured HTTP methods:

- POST
- PUT
- PATCH

These receiver routes are permitted without JWT authentication in Spring Security.

## 5.1 Why Is the Receiver Public?

External services such as payment providers cannot normally authenticate to TraceNest using a user's TraceNest JWT.

They need a URL to which they can send webhook events.

The receiver therefore uses a unique token embedded in the URL.

The token identifies the endpoint.

The receiver is public in terms of JWT authentication, but it is not an unrestricted anonymous endpoint: the token must identify an active webhook endpoint.

## 5.2 Incoming Webhook Flow

```text
External Provider
       |
       | HTTP Request
       v
WebhookReceiverController
       |
       v
Extract Token
       |
       v
WebhookEndpointService
       |
       v
Calculate SHA-256 Hash
       |
       v
Find Endpoint by Token Hash
       |
       v
Check Endpoint Exists and Is Active
       |
       +---- Invalid/Inactive
       |         |
       |         v
       |      Reject Request
       |
       +---- Valid
                 |
                 v
          Read Request Metadata
                 |
                 v
          Capture HTTP Method
                 |
                 v
          Capture Headers
                 |
                 v
          Capture Content Type
                 |
                 v
          Capture Payload
                 |
                 v
          Capture Source IP
                 |
                 v
          Create WebhookEvent
                 |
                 v
          Save to PostgreSQL
                 |
                 v
          Return Successful Response
```

## 5.3 Token Lookup

The endpoint service performs a token lookup.

The raw token is hashed using SHA-256.

The repository searches using the hash.

The endpoint must also be active.

This means a valid token belonging to an inactive endpoint is not sufficient to receive an event.

## 5.4 Why Not Require JWT for Webhook Reception?

The external provider is not a logged-in TraceNest user.

Requiring JWT authentication would prevent normal webhook providers from sending events.

The endpoint token provides a separate authentication mechanism for this public integration.

## 5.5 What Information Is Captured?

The receiver captures the information required to inspect and replay the request.

| Information | Purpose |
|---|---|
| HTTP method | Reconstruct the request method |
| Headers | Inspect incoming metadata |
| Content type | Preserve request content type |
| Payload | Inspect and replay the body |
| Source IP | Record request origin information |
| Received timestamp | Build event history and analytics |
| Endpoint reference | Associate the event with its receiver |

## 5.6 Why Persist the Event?

Webhook requests are often transient.

If the receiving application does not preserve the request, the developer may lose the ability to inspect it after the provider has completed delivery.

Persisting the event allows TraceNest to provide a durable inspection history.

---

# 6. Webhook Event Listing and Details

The event inspection functionality is handled by:

```text
WebhookEventController
WebhookEventService
WebhookEventRepository
```

## 6.1 List Events for an Endpoint

```http
GET /api/webhook-endpoints/{endpointId}/events
```

This returns recent events received by the specified endpoint.

Before retrieving events, the backend verifies that the endpoint belongs to the authenticated user.

The repository retrieves the latest 50 events using:

```java
findTop50ByEndpoint_IdOrderByReceivedAtDesc(endpointId)
```

The response uses:

```text
WebhookEventSummaryResponse
```

## 6.2 Why Only the Latest 50?

A webhook endpoint can receive a large number of events.

Returning every event would create an unbounded API response.

The latest 50 records provide a useful recent history while keeping response size controlled.

Pagination can be introduced when the product needs deeper history.

## 6.3 Event Summary Response

The summary response contains the information needed to display an event list.

Typical information includes:

- Event ID.
- HTTP method.
- Content type.
- Source IP.
- Received timestamp.

The summary avoids returning the full payload for every event in a list.

This is useful because webhook payloads can be large.

## 6.4 Get Event Details

```http
GET /api/webhook-events/{eventId}
```

The service retrieves the event and verifies that its endpoint belongs to the authenticated user.

The response uses:

```text
WebhookEventDetailResponse
```

The detailed response includes the stored payload and request metadata.

## 6.5 Parsing Headers with Jackson

Headers are stored in the database as JSON text.

When the detail response is prepared, `ObjectMapper` converts the stored JSON into a `LinkedHashMap`.

Why `LinkedHashMap`?

It preserves insertion order, which makes the resulting header representation predictable.

The event service is responsible for converting persisted data into the response structure.

## 6.6 Why Separate Summary and Detail DTOs?

Returning complete payloads in every list response would increase database and network work.

Separate DTOs allow:

- Lightweight event lists.
- Detailed inspection when a user selects an event.
- Cleaner API response contracts.
- Better control over large payloads.

---

# 7. Webhook Analytics

The analytics functionality is handled by:

```text
WebhookAnalyticsController
WebhookAnalyticsService
WebhookEventRepository
WebhookHourlyStatsProjection
WebhookAnalyticsResponse
```

It provides both endpoint-level and global analytics.

## 7.1 Endpoint Analytics

```http
GET /api/webhook-endpoints/{endpointId}/analytics
```

Returns analytics for one endpoint.

The service verifies ownership before calculating statistics.

## 7.2 Global Webhook Analytics

```http
GET /api/webhook-analytics/overview
```

Returns an overview of webhook activity for the authenticated user.

The global overview is not tied to a single endpoint.

That is why endpoint-specific fields such as endpoint ID and endpoint name can be null in the global response.

## 7.3 Analytics Information

The response includes information such as:

- Total events.
- Events received today.
- Events received in the last 24 hours.
- Latest event timestamp.
- Hourly event distribution.

These statistics help developers understand webhook traffic patterns.

## 7.4 Why Use Database Aggregation?

A naive implementation would retrieve every event and calculate hourly counts in Java.

That would require loading potentially large amounts of data into application memory.

Instead, TraceNest uses PostgreSQL aggregation.

The repository uses:

```sql
date_trunc('hour', received_at)
```

This groups timestamps into hourly buckets.

The database performs the grouping and aggregation before returning the results.

## 7.5 Why Use a Projection?

The repository returns aggregated data through:

```text
WebhookHourlyStatsProjection
```

A projection represents the selected query result without requiring a complete entity.

For analytics, the application needs grouped values rather than full WebhookEvent entities.

This reduces unnecessary object loading.

## 7.6 Hourly Analytics Flow

```text
Analytics Request
       |
       v
WebhookAnalyticsController
       |
       v
WebhookAnalyticsService
       |
       v
Verify Endpoint Ownership
       |
       v
WebhookEventRepository
       |
       v
PostgreSQL Aggregation
       |
       v
date_trunc('hour', received_at)
       |
       v
Hourly Projection Results
       |
       v
WebhookAnalyticsResponse
       |
       v
Return Analytics
```

## 7.7 Important Analytics Limitation

The current hourly aggregation returns hours in which events exist.

It does not automatically generate every missing hour with a zero count.

For example:

```text
10:00 -> 5 events
11:00 -> 0 events
12:00 -> 3 events
```

The current query may return only:

```text
10:00 -> 5 events
12:00 -> 3 events
```

The frontend may need to fill missing time buckets with zero values if a continuous chart is required.

The analytics timestamps also use the database/application's current local-time behavior. They should not be described as timezone-normalized UTC analytics unless the implementation is changed to enforce that.

---

# 8. Webhook Replay

Webhook replay is one of the most useful features in TraceNest.

It allows a developer to take an already received event and send it again to a destination URL.

The replay functionality is handled by:

```text
WebhookReplayController
WebhookReplayService
WebhookReplayRepository
```

## 8.1 Why Is Replay Useful?

Suppose a payment provider sends an event to TraceNest.

The developer inspects the event and discovers that their application was temporarily unavailable.

They can replay the event to their local development endpoint or another test destination.

This allows the developer to test the receiving application without asking the external provider to generate the event again.

## 8.2 Replay API

```http
POST /api/webhook-events/{eventId}/replays
```

The request uses:

```text
WebhookReplayRequest
```

It contains:

- `destinationUrl`
- Optional custom headers

The service retrieves the original event and prepares an outbound request.

## 8.3 Replay Execution Flow

```text
Client
  |
  | POST /api/webhook-events/{eventId}/replays
  v
WebhookReplayController
  |
  v
WebhookReplayService
  |
  v
Get Authenticated User ID
  |
  v
Retrieve Event Using Owner-Scoped Query
  |
  v
Validate Destination URL
  |
  v
Build Outbound Request
  |
  +--> Original HTTP Method
  |
  +--> Original Payload
  |
  +--> Original Content Type
  |
  +--> Allowed Custom Headers
  |
  v
Execute HTTP Request
  |
  v
Measure Response Time
  |
  v
Determine SUCCESS or FAILED
  |
  v
Create WebhookReplay
  |
  v
Save Replay History
  |
  v
Return Replay Response
```

## 8.4 Preserve the Original HTTP Method

The replay uses the method stored in the original webhook event.

For example:

- Original POST remains POST.
- Original PUT remains PUT.
- Original PATCH remains PATCH.

This is important because changing the method could change the meaning of the request.

## 8.5 Preserve the Original Payload

The original payload is reused during replay.

The purpose is to reproduce the received event rather than create a different request.

This is particularly useful when debugging payload parsing or event-handling logic.

## 8.6 Preserve Content Type

The original content type is preserved when constructing the replay request.

For example:

```http
Content-Type: application/json
```

The receiving application therefore gets the original payload format information.

## 8.7 Custom Headers

The replay request supports custom headers.

These allow a developer to provide destination-specific values.

For example:

```json
{
  "destinationUrl": "https://example.com/webhook",
  "headers": {
    "X-Test-Environment": "development"
  }
}
```

The actual request DTO defines the accepted structure.

The implementation applies validation to custom headers:

- Maximum of 30 custom headers.
- Header names and values are validated.
- Forbidden header overrides are rejected.

The replay does not blindly copy incoming authorization headers, cookies or all original headers.

This is intentional.

Forwarding credentials from the original provider to an arbitrary destination could expose sensitive information.

## 8.8 Why Not Copy Authorization and Cookies?

Imagine the original provider sends:

```http
Authorization: Bearer provider-secret
Cookie: session=...
```

If TraceNest automatically forwards these values to a user-supplied destination URL, the credentials could be exposed to an unintended host.

Therefore, replay reconstructs the relevant request data without blindly forwarding sensitive incoming credentials.

## 8.9 Destination URL Validation

The destination URL is validated before making an outbound request.

The replay service uses the URL safety validation functionality.

The validator rejects unsafe destinations, including localhost and private or reserved network addresses.

This is important because replay accepts a destination URL from the authenticated user.

Without validation, a malicious user could attempt to make TraceNest contact internal services.

See Document 04 for the detailed SSRF protection design.

## 8.10 HTTP Client Configuration

The replay implementation uses Java's `HttpClient`.

The configured behavior includes:

| Setting | Value |
|---|---|
| Connect timeout | 5 seconds |
| Request timeout | 15 seconds |
| HTTP version | HTTP/1.1 |
| Redirect following | Disabled |

Redirects are disabled so that a destination cannot silently redirect the replay request to another host.

The replay implementation has its own HTTP client configuration; it should not be described as using the shared Apache HttpClient configuration unless the implementation is deliberately refactored.

## 8.11 Replay Success and Failure

The current replay policy is:

| HTTP Result | Replay Status |
|---|---|
| 2xx | SUCCESS |
| 3xx | SUCCESS |
| 4xx | FAILED |
| 5xx | FAILED |
| Request exception | FAILED |

The service records the result of the replay.

It stores:

- Replay status.
- HTTP response status code, when available.
- Response time.
- Error information, when available.
- Replay timestamp.
- Destination URL.

## 8.12 Why Persist Every Replay?

Suppose the developer replays an event three times.

The results might be:

```text
Replay 1 -> 500 FAILED
Replay 2 -> 400 FAILED
Replay 3 -> 200 SUCCESS
```

If only the latest result were stored, the developer would lose the history of previous attempts.

A separate WebhookReplay entity preserves every attempt.

---

# 9. Replay History

The replay history endpoint is:

```http
GET /api/webhook-events/{eventId}/replays
```

It returns recent replay attempts for the event.

The repository uses an owner-scoped query equivalent to:

```java
findTop50ByEvent_IdAndEvent_Endpoint_Owner_IdOrderByReplayedAtDesc(
    eventId,
    ownerId
)
```

This retrieves up to 50 replay records belonging to events owned by the authenticated user.

## 9.1 Why Owner-Scoped Replay History?

A replay record belongs to an event.

An event belongs to an endpoint.

An endpoint belongs to a user.

Therefore, replay history access must verify ownership through the relationship:

```text
WebhookReplay
    |
    v
WebhookEvent
    |
    v
WebhookEndpoint
    |
    v
UserAccount
```

The service does not rely only on the replay ID or event ID.

It verifies the relationship to the authenticated owner.

## 9.2 Why Only 50 Replay Records?

Replay attempts can accumulate over time.

The endpoint returns a bounded number of recent attempts to avoid an unbounded response.

Pagination can be introduced if deeper replay history is required.

---

# 10. Security Design

The webhook module has two different security boundaries.

## 10.1 Public Receiver Security

The public receiver:

- Does not require JWT authentication.
- Requires a valid endpoint token.
- Hashes the token before lookup.
- Rejects unknown tokens.
- Rejects inactive endpoints.

The token acts as a credential for the public receiver.

## 10.2 Private Management Security

The following operations require authenticated access:

- Creating webhook endpoints.
- Listing endpoints.
- Retrieving endpoint details.
- Activating or deactivating endpoints.
- Listing events.
- Retrieving event details.
- Retrieving analytics.
- Replaying events.
- Viewing replay history.

The backend obtains the authenticated user ID from the security context.

Repository queries enforce ownership.

## 10.3 Why Is Ownership Checked in the Service Layer?

Controllers should not be the only place where authorization rules are implemented.

Service-level ownership checks ensure that the business operation itself is protected.

For example, replaying an event requires the service to retrieve it using an owner-scoped repository query.

This prevents the service from accidentally replaying an event simply because a valid UUID was supplied.

## 10.4 Public Receiver Versus Private APIs

| Operation | JWT Required? | Security Mechanism |
|---|---|---|
| Receive webhook | No | Endpoint token |
| Create endpoint | Yes | JWT |
| List endpoints | Yes | JWT + ownership |
| View endpoint | Yes | JWT + ownership |
| List events | Yes | JWT + ownership |
| View event details | Yes | JWT + ownership |
| View analytics | Yes | JWT + ownership |
| Replay event | Yes | JWT + ownership + URL validation |
| View replay history | Yes | JWT + ownership |

---

# 11. Why These Technologies and Design Choices?

## 11.1 PostgreSQL

Webhook events need persistent storage.

PostgreSQL provides:

- Reliable relational persistence.
- Foreign-key relationships.
- Indexes.
- Aggregate queries.
- Timestamp handling.
- Transaction support.

It is suitable for the current relational design.

## 11.2 Spring Data JPA

Spring Data JPA provides repository abstractions for:

- Saving endpoints.
- Finding events.
- Retrieving replay history.
- Enforcing owner-scoped queries.
- Retrieving bounded result sets.

It reduces repetitive database-access code.

## 11.3 Jackson ObjectMapper

Webhook headers are stored as JSON text.

Jackson converts the stored JSON into Java maps when preparing event detail responses.

This allows flexible header structures.

## 11.4 PostgreSQL date_trunc

The analytics module uses PostgreSQL's `date_trunc` function to group received events by hour.

This moves aggregation work into the database instead of loading all event records into Java.

## 11.5 UUID Identifiers

UUIDs provide consistent identifiers across endpoint, event and replay entities.

They also avoid exposing simple sequential database IDs.

## 11.6 Separate Replay Entity

A separate replay table preserves every replay attempt.

This is necessary for debugging and auditability.

## 11.7 Token Hashing

The endpoint token is stored as a SHA-256 hash rather than as plaintext.

This reduces the impact of a database disclosure.

---

# 12. Important Limitations and Production Considerations

The current implementation provides the core webhook inspection workflow. There are additional considerations for a larger production deployment.

## 12.1 Payload Size Limits

Webhook payloads can be large.

A production receiver should enforce an explicit maximum request-body size.

This prevents a sender from consuming excessive application memory or database storage.

The limit should be enforced before the full request body is accepted and persisted.

## 12.2 Payload Retention

Webhook events can accumulate indefinitely.

A production system should define a retention policy.

Possible approaches:

- Keep detailed events for a fixed number of days.
- Archive older events.
- Allow users to delete old events.
- Apply account-level storage limits.

Retention must be designed carefully because replay depends on the original event data.

## 12.3 Sensitive Payload Data

Webhook payloads may contain:

- Customer information.
- Payment metadata.
- Email addresses.
- Identifiers.
- Provider-specific credentials.

TraceNest should treat stored payloads and headers as potentially sensitive.

Future improvements could include:

- Encryption at rest.
- Header redaction.
- Payload redaction rules.
- Configurable retention.
- Restricted event access and auditing.

## 12.4 Token Leakage

The receiver token is included in the URL.

URLs may appear in:

- Application logs.
- Reverse-proxy logs.
- Browser history.
- Screenshots.
- Monitoring systems.

The token should therefore be treated as a secret.

Future improvements could include token rotation and explicit revocation.

## 12.5 Source IP Trust

The receiver captures source IP information.

If TraceNest is deployed behind a reverse proxy, the remote address visible to the application may be the proxy address.

Forwarded headers should only be trusted when supplied by a known, correctly configured proxy.

Blindly trusting arbitrary `X-Forwarded-For` headers would allow clients to spoof source IP information.

## 12.6 Replay Is Not Idempotent

Replaying a webhook can cause the destination application to process the same event more than once.

For example, replaying a payment event could trigger duplicate business operations if the destination does not implement idempotency.

The developer must understand that replay sends another HTTP request; it does not guarantee that the receiving application will safely ignore duplicates.

A future feature could support an idempotency key or replay-specific header.

## 12.7 Replay Destination Security

The destination URL is user-controlled.

URL validation is necessary to reduce SSRF risks.

However, application-level validation should be complemented by network-level egress restrictions in production.

## 12.8 Replay HTTP Client Difference

The replay implementation uses Java `HttpClient`, while the shared outbound HTTP configuration for monitoring and API testing uses Apache HttpClient.

This means the outbound client configuration is not fully centralized across every module.

A future refactor could move replay to the shared Apache HttpClient, provided the replay-specific requirements remain satisfied.

## 12.9 Event Processing Is Synchronous

The receiver persists the incoming event as part of the HTTP request flow.

For higher traffic volumes, a queue-based architecture could separate event ingestion from downstream processing.

For example:

```text
External Provider
       |
       v
Webhook Receiver
       |
       v
Persist Event
       |
       v
Message Queue
       |
       v
Background Worker
       |
       v
Additional Processing
```

The current implementation is a direct synchronous ingestion and persistence workflow, not a message-queue-based processing system.

## 12.10 Analytics Timezone

Hourly analytics use PostgreSQL timestamp grouping.

The current implementation should be understood in terms of its configured database/application timezone behavior.

A multi-region product should define a consistent timezone policy, preferably storing timestamps in UTC and converting them for display.

## 12.11 No Guaranteed Delivery Retry System

Webhook inspection and manual replay are not the same as a guaranteed delivery queue.

The current module stores incoming events and allows users to replay them manually.

It does not automatically guarantee redelivery to a failed destination.

That would be a separate delivery-retry feature.

---

# 13. Testing Checklist

## 13.1 Endpoint Management

- [ ] Create a webhook endpoint.
- [ ] Confirm a receiver URL is returned.
- [ ] Confirm the raw token is not stored in the database.
- [ ] Confirm the token hash is stored.
- [ ] List endpoints for the authenticated user.
- [ ] Retrieve an endpoint by ID.
- [ ] Update endpoint active state.
- [ ] Confirm an inactive endpoint rejects incoming requests.
- [ ] Confirm one user cannot access another user's endpoint.

## 13.2 Public Webhook Reception

- [ ] Send a POST request using a valid token.
- [ ] Send a PUT request using a valid token.
- [ ] Send a PATCH request using a valid token.
- [ ] Confirm an invalid token is rejected.
- [ ] Confirm an inactive endpoint is rejected.
- [ ] Confirm the HTTP method is stored.
- [ ] Confirm headers are stored.
- [ ] Confirm content type is stored.
- [ ] Confirm payload is stored.
- [ ] Confirm source IP is captured.
- [ ] Confirm received timestamp is recorded.
- [ ] Confirm an event is associated with the correct endpoint.

## 13.3 Event Inspection

- [ ] List recent events for an endpoint.
- [ ] Confirm the latest 50 events are returned.
- [ ] Confirm events are ordered newest first.
- [ ] Retrieve an individual event.
- [ ] Confirm headers are parsed into a map.
- [ ] Confirm payload is returned.
- [ ] Confirm another user cannot retrieve the event.
- [ ] Confirm another user cannot list the endpoint's events.

## 13.4 Analytics

- [ ] Retrieve endpoint analytics.
- [ ] Retrieve global analytics.
- [ ] Confirm endpoint ownership is enforced.
- [ ] Confirm total event count.
- [ ] Confirm today's event count.
- [ ] Confirm last-24-hour event count.
- [ ] Confirm latest event timestamp.
- [ ] Confirm hourly aggregation.
- [ ] Confirm global analytics are scoped to the authenticated user.
- [ ] Confirm hours without events are handled appropriately by the frontend.

## 13.5 Replay

- [ ] Replay an existing event.
- [ ] Confirm the destination URL is validated.
- [ ] Confirm the original HTTP method is preserved.
- [ ] Confirm the original payload is preserved.
- [ ] Confirm the original content type is preserved.
- [ ] Confirm valid custom headers are applied.
- [ ] Confirm forbidden header overrides are rejected.
- [ ] Confirm more than 30 custom headers are rejected.
- [ ] Confirm localhost/private destinations are rejected.
- [ ] Confirm redirects are not followed.
- [ ] Confirm 2xx and 3xx responses produce SUCCESS.
- [ ] Confirm 4xx and 5xx responses produce FAILED.
- [ ] Confirm request exceptions produce FAILED.
- [ ] Confirm response time is stored.
- [ ] Confirm replay history is persisted.
- [ ] Confirm replay history is owner-scoped.

---

# 14. Interview-Ready Questions and Answers

## Q1. What is a webhook?

**Answer:**

A webhook is an HTTP callback sent by one system to another when a particular event occurs. Instead of repeatedly polling an external API, the receiving system exposes an endpoint and the sender sends an HTTP request when an event happens.

## Q2. Explain the Webhook Inspector module in TraceNest.

**Answer:**

TraceNest allows users to create webhook endpoints and configure external services to send events to them. The receiver identifies the endpoint using a unique token, stores the incoming request method, headers, content type, payload and metadata, and makes the event available for inspection. Users can view event history, analyze traffic and replay previous events to another destination.

## Q3. Why does the webhook receiver not require JWT authentication?

**Answer:**

External webhook providers are not authenticated TraceNest users and generally cannot use a TraceNest JWT. The receiver therefore uses a unique high-entropy endpoint token. Private management APIs still require JWT authentication and owner-scoped access.

## Q4. How do you secure webhook endpoint tokens?

**Answer:**

We generate a random URL-safe token using 32 bytes of randomness. We return the raw token as part of the receiver URL, but store only its SHA-256 hash. When a webhook arrives, we hash the supplied token and look up the endpoint using that hash. We also verify that the endpoint is active.

## Q5. Why use SHA-256 instead of BCrypt for endpoint tokens?

**Answer:**

BCrypt is designed for human-selected passwords, which usually have limited entropy and benefit from deliberately expensive hashing. Our endpoint tokens are randomly generated high-entropy credentials. SHA-256 provides an efficient cryptographic lookup hash for this use case.

## Q6. How do you prevent one user from accessing another user's webhook events?

**Answer:**

We associate every webhook endpoint with a UserAccount. Events belong to endpoints, and replay records belong to events. For private operations, we obtain the authenticated user ID and use owner-scoped repository queries. We do not rely only on a supplied UUID.

## Q7. Why store webhook headers as JSON?

**Answer:**

HTTP headers vary between providers and requests. Creating a database column for every possible header would not be practical. We store the header map as JSON text and use Jackson to parse it when returning event details.

## Q8. Why store the original payload?

**Answer:**

The payload is the actual data sent by the external provider. Persisting it allows developers to inspect the event later, debug integrations and replay the same request without requiring the provider to send the event again.

## Q9. Why have separate summary and detail DTOs?

**Answer:**

Event lists can contain many records, and payloads may be large. The summary DTO returns only the information required for the list view. The detail DTO returns the full payload and headers when the developer opens a particular event. This reduces unnecessary data transfer.

## Q10. How do you implement webhook analytics?

**Answer:**

We use PostgreSQL aggregation queries. The repository groups events by hour using `date_trunc('hour', received_at)` and returns projection results. The analytics service maps these values into the response DTO. This avoids loading every event into application memory just to calculate hourly statistics.

## Q11. What is a Spring Data projection?

**Answer:**

A projection represents a selected subset or aggregate result from a database query. For analytics, we need values such as an hour and its event count, not the complete WebhookEvent entity. The projection avoids loading unnecessary entity fields.

## Q12. Explain webhook replay.

**Answer:**

Replay takes a previously received event and sends it again to a user-provided destination URL. We retrieve the original event using an owner-scoped query, validate the destination, reconstruct the request using the original method, payload and content type, apply allowed custom headers, execute the outbound request and persist the replay result.

## Q13. Why store replay attempts in a separate table?

**Answer:**

One event can be replayed multiple times, and each attempt can have a different result. A separate WebhookReplay entity preserves every attempt, including destination URL, response status, response time, error information and replay timestamp. This gives us a complete replay history.

## Q14. Why don't you copy every original header during replay?

**Answer:**

Incoming headers can contain authorization credentials, cookies and other sensitive information. Automatically forwarding them to an arbitrary destination could leak secrets. We preserve the relevant request information and allow validated custom headers instead of blindly copying credentials.

## Q15. How do you prevent SSRF during replay?

**Answer:**

The replay destination is user-controlled, so we validate it before making an outbound request. The URL safety validator rejects unsafe schemes and localhost, private and reserved network destinations. We also disable automatic redirect following. For production, I would complement application validation with network-level egress restrictions.

## Q16. Why disable redirects during replay?

**Answer:**

If redirects were followed automatically, the destination could redirect the request to another host, potentially bypassing the original destination validation. Disabling redirects ensures the replay evaluates the configured destination directly.

## Q17. What happens if replay returns HTTP 500?

**Answer:**

The replay is marked FAILED. We persist the response status code, response time and relevant error information so the developer can inspect the result later.

## Q18. Is replay the same as retry?

**Answer:**

No. Replay is an explicit operation that sends a previously captured event to a destination again. A retry system automatically resends a failed delivery according to a configured policy. TraceNest currently provides manual replay and replay history rather than a guaranteed automatic delivery retry system.

## Q19. What are the risks of replaying webhook events?

**Answer:**

The destination may process the same event more than once. If its business logic is not idempotent, duplicate operations could occur. For example, a payment handler might process the same event twice. A production system should support idempotency keys or duplicate-event detection.

## Q20. Why use PostgreSQL for hourly analytics instead of calculating everything in Java?

**Answer:**

PostgreSQL can group and aggregate records close to where the data is stored. This avoids transferring every event to the application and reduces memory usage. We use a projection to retrieve only the aggregated values required by the response.

## Q21. What would you improve in the webhook module for production?

**Answer:**

I would add configurable payload-size limits, retention policies, payload and header redaction, token rotation, more explicit timezone handling, stronger source-IP handling behind proxies, distributed event processing and improved replay idempotency. I would also consider moving synchronous ingestion to a queue-based architecture if traffic volume justified it.

---

# 15. Source Files to Review

Read the implementation in this order.

## Endpoint Management

1. `entity/WebhookEndpoint.java`
2. `repository/WebhookEndpointRepository.java`
3. `service/WebhookEndpointService.java`
4. `controller/WebhookEndpointController.java`

## Public Receiver

5. `controller/WebhookReceiverController.java`
6. `entity/WebhookEvent.java`
7. `repository/WebhookEventRepository.java`

## Event Inspection

8. `dto/WebhookEventSummaryResponse.java`
9. `dto/WebhookEventDetailResponse.java`
10. `service/WebhookEventService.java`
11. `controller/WebhookEventController.java`

## Analytics

12. `projection/WebhookHourlyStatsProjection.java`
13. `dto/WebhookAnalyticsResponse.java`
14. `service/WebhookAnalyticsService.java`
15. `controller/WebhookAnalyticsController.java`
16. `repository/WebhookEventRepository.java`

## Replay

17. `entity/WebhookReplay.java`
18. `repository/WebhookReplayRepository.java`
19. `dto/WebhookReplayRequest.java`
20. `dto/WebhookReplayResponse.java`
21. `service/WebhookReplayService.java`
22. `controller/WebhookReplayController.java`

## Security and Configuration

23. `security/UrlSafetyValidator.java`
24. `config/SecurityConfig.java`
25. `config/OutboundHttpClientConfig.java`
26. `src/main/resources/application.properties`
27. `src/main/resources/db/migration/V1__initial_schema.sql`

---

# 16. Final Mental Model

Remember the Webhook Inspector module as five connected responsibilities.

## 1. Create Receiver

`WebhookEndpointController` + `WebhookEndpointService`

Create a user-owned endpoint and generate its unique receiver token.

## 2. Receive Event

`WebhookReceiverController`

Accept public webhook requests using the endpoint token and persist the incoming request.

## 3. Inspect Event

`WebhookEventController` + `WebhookEventService`

Retrieve recent events and detailed payloads with owner verification.

## 4. Analyze Traffic

`WebhookAnalyticsController` + `WebhookAnalyticsService`

Calculate endpoint-specific and global webhook statistics using PostgreSQL aggregation.

## 5. Replay Event

`WebhookReplayController` + `WebhookReplayService`

Reconstruct an outbound request from the original event, validate the destination, execute it and persist replay history.

The complete flow:

```text
Create Webhook Endpoint
        |
        v
Generate Random Token
        |
        v
Return Public Receiver URL
        |
        v
External Provider Sends Event
        |
        v
Validate Endpoint Token
        |
        v
Persist WebhookEvent
        |
        +--------------------------+
        |                          |
        v                          v
   Inspect Event              Analytics
        |                          |
        v                          v
   View Payload              Aggregate Events
        |
        v
   Replay Event
        |
        v
   Validate Destination
        |
        v
   Send Outbound Request
        |
        v
   Persist WebhookReplay
        |
        v
   View Replay History
```

The most important architectural distinction is:

**The public receiver uses a token to identify an active endpoint. All management, inspection, analytics and replay operations use JWT authentication and owner-scoped authorization.**

---

**End of Document 06 — Webhook Inspector and Replay**
