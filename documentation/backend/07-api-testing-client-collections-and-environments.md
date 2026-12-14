
# TraceNest Backend — Document 07
# API Testing Client, Collections, Saved Requests and Environments

**Technology Stack:** Java 17, Spring Boot 4.2.0, Spring Data JPA, PostgreSQL, Jackson, Apache HttpClient 5, Spring Security, JWT

---

# 1. Purpose and Scope

The API Testing module allows developers to send HTTP requests directly from TraceNest.

It provides functionality similar to a lightweight API testing client.

Developers can:

1. Send HTTP requests to external APIs.
2. Select an HTTP method.
3. Configure request headers.
4. Provide a request body.
5. Execute requests.
6. Inspect response status and response body.
7. Measure response time.
8. Save frequently used requests.
9. Organize saved requests into collections.
10. Create environments containing reusable variables.
11. Resolve variables inside request URLs, headers and bodies.
12. View execution history.

## 1.1 Why Does TraceNest Need an API Testing Client?

API developers frequently need to test endpoints during development.

For example, consider an authentication API:

```http
POST https://api.example.com/auth/login
Content-Type: application/json
```

Request body:

```json
{
  "email": "developer@example.com",
  "password": "test-password"
}
```

The developer needs to inspect:

- Whether the endpoint is reachable.
- Whether the server returns HTTP 200.
- Whether the response contains the expected data.
- How long the request takes.
- Whether the endpoint returns an error.
- Whether the same request works in another environment.

TraceNest provides a way to execute and record these requests.

## 1.2 Main Components

The module has four connected areas.

| Component | Responsibility |
|---|---|
| API Testing Client | Executes HTTP requests |
| Saved Requests | Stores reusable request configurations |
| Collections | Organizes saved requests |
| Environments | Stores reusable variables |

Execution history records the outcome of an executed request.

---

# 2. High-Level Architecture

The API Testing module follows the same controller-service-repository architecture used elsewhere in TraceNest.

```text
Client
  |
  v
Controller
  |
  v
Service Layer
  |
  +----------------------+
  |                      |
  v                      v
Request Validation    Variable Resolution
  |                      |
  +----------+-----------+
             |
             v
       HTTP Execution
             |
             v
       Apache HttpClient
             |
             v
       External API
             |
             v
       HTTP Response
             |
             v
       Execution Result
             |
             v
       Save History
             |
             v
       Return Response
```

The persistence-related flow is separate:

```text
Saved Request
     |
     v
Saved Request Service
     |
     v
Saved Request Repository
     |
     v
PostgreSQL
```

Collections and environments have their own persistence operations.

This separation keeps the request execution process independent from the organization and storage of reusable request configurations.

---

# 3. Package Responsibilities

The important packages involved in this module are:

| Package | Responsibility |
|---|---|
| controller | Exposes API testing and management endpoints |
| service | Executes requests and implements business logic |
| entity | Defines persistent database models |
| repository | Provides database queries |
| dto | Defines request and response structures |
| security | Provides URL safety validation |
| config | Configures the shared outbound HTTP client |

The main classes to understand are:

- `ApiTestingService`
- `UrlSafetyValidator`
- `ApiRequestExecution`
- `ApiSavedRequest`
- `ApiRequestCollection`
- `ApiEnvironment`

The corresponding controllers, services and repositories handle the individual CRUD and execution operations.

---

# 4. API Request Execution

The most important operation in this module is executing an HTTP request.

The service responsible for this functionality is:

```text
ApiTestingService
```

## 4.1 Supported HTTP Methods

The API testing client supports:

- GET
- POST
- PUT
- PATCH
- DELETE

These methods cover the common HTTP operations developers use while testing REST APIs.

## 4.2 Request Information

An API request generally contains:

| Property | Purpose |
|---|---|
| URL | Destination endpoint |
| Method | HTTP operation |
| Headers | Additional request metadata |
| Body | Request payload |
| Environment | Optional variable source |

Example:

```json
{
  "method": "POST",
  "url": "https://api.example.com/users",
  "headers": {
    "Content-Type": "application/json"
  },
  "body": "{\"name\":\"John\",\"email\":\"john@example.com\"}"
}
```

The request DTO represents the incoming configuration.

The service processes that configuration and constructs the actual outbound HTTP request.

## 4.3 Execution Lifecycle

The execution process follows these steps:

1. Receive the execution request.
2. Identify the authenticated user.
3. Validate the request information.
4. Resolve environment variables if an environment is selected.
5. Validate the final destination URL.
6. Validate headers and request body constraints.
7. Construct the outbound HTTP request.
8. Execute it using the configured HTTP client.
9. Capture the response.
10. Calculate response time.
11. Create an execution history record.
12. Return the execution result.

Conceptually:

```text
Incoming Request
       |
       v
Authenticate User
       |
       v
Validate Request
       |
       v
Resolve Variables
       |
       v
Validate Final URL
       |
       v
Validate Headers and Body
       |
       v
Build HTTP Request
       |
       v
Execute Request
       |
       v
Capture Response
       |
       v
Calculate Duration
       |
       v
Persist Execution History
       |
       v
Return Result
```

## 4.4 Why Is Execution Logic in a Service?

The controller should handle HTTP input and output.

It should not contain the complete outbound execution process.

The service is responsible for:

- Business validation.
- Variable resolution.
- URL validation.
- Request construction.
- HTTP execution.
- Response processing.
- History persistence.

This makes the execution logic easier to maintain and reuse.

---

# 5. Outbound HTTP Client

TraceNest uses Apache HttpClient 5 for shared outbound HTTP operations.

The HTTP client is configured centrally in:

```text
config/OutboundHttpClientConfig.java
```

The API testing service uses the shared configured HTTP client rather than creating a new client for every request.

## 5.1 Why Apache HttpClient?

Java provides a built-in `java.net.http.HttpClient`.

However, Apache HttpClient provides additional configuration capabilities, including:

- Connection pooling.
- Custom DNS resolution.
- Connection management.
- Connection lease timeout.
- Idle connection eviction.
- Expired connection eviction.
- Redirect control.
- Retry control.

These capabilities are useful when a backend application performs frequent outbound HTTP operations.

## 5.2 Connection Pooling

Creating a new connection for every outbound request adds overhead.

A connection pool allows the application to reuse available connections.

The configured shared connection manager uses:

| Setting | Value |
|---|---:|
| Maximum total connections | 100 |
| Maximum connections per route | 20 |
| Connection TTL | 60 seconds |
| Idle connection eviction | 30 seconds |

A route represents a connection path to a destination.

For example, requests to the same host and port can use the same route.

### Why Use a Connection Pool?

Without pooling:

```text
Request 1 -> Create Connection -> Execute -> Close
Request 2 -> Create Connection -> Execute -> Close
Request 3 -> Create Connection -> Execute -> Close
```

With pooling:

```text
Request 1 -> Reusable Connection
Request 2 -> Reuse Connection
Request 3 -> Reuse Connection
```

Connection reuse can reduce connection establishment overhead.

## 5.3 Timeouts

The shared client configuration includes:

| Timeout | Value | Purpose |
|---|---:|---|
| Connect timeout | 5 seconds | Time allowed to establish a connection |
| Socket timeout | 20 seconds | Time allowed while waiting for socket data |
| Connection lease timeout | 5 seconds | Time allowed to obtain a pooled connection |
| Response timeout | 20 seconds | Response waiting limit |

Timeouts prevent outbound requests from waiting indefinitely.

For example, if an external server becomes unresponsive, the application should not allow the request to occupy resources forever.

## 5.4 Redirects Disabled

Automatic redirects are disabled in the shared HTTP client.

For example:

```text
https://example.com/api
        |
        v
HTTP 302
        |
        v
https://another-host.com/api
```

If redirects were followed automatically, the HTTP client could contact a second destination without the application explicitly validating it.

This is particularly important because TraceNest accepts user-provided URLs.

## 5.5 Automatic Retries Disabled

Automatic retries are disabled.

Why?

A request may have side effects.

For example:

```http
POST /payments
```

If the server processes the payment but the response is lost, automatically retrying the request could create a duplicate operation.

The API testing client should report the execution result rather than silently retrying requests.

## 5.6 Custom DNS Resolver

The shared HTTP client uses:

```text
security/ValidatedDnsResolver.java
```

It integrates outbound DNS resolution with the URL safety validation mechanism.

The purpose is to prevent a hostname from resolving to an unsafe internal or reserved address after initial URL validation.

The resolver delegates hostname resolution to the URL safety validator.

This is part of the SSRF protection covered in Document 04.

---

# 6. URL Safety and SSRF Protection

The API testing client accepts URLs supplied by users.

This creates a security risk.

A malicious user might attempt to make TraceNest access internal services.

For example:

```text
http://localhost:8080
http://127.0.0.1
http://192.168.1.10
http://169.254.169.254
```

These addresses may refer to:

- The application itself.
- Internal network services.
- Private infrastructure.
- Cloud metadata services.

This is known as Server-Side Request Forgery, or SSRF.

## 6.1 UrlSafetyValidator

TraceNest uses:

```text
security/UrlSafetyValidator.java
```

to validate outbound URLs.

The validator checks:

1. URL syntax.
2. Allowed schemes.
3. Hostname availability.
4. User information in the URL.
5. URL fragments.
6. Restricted ports.
7. Restricted hostnames.
8. Resolved IP addresses.
9. Private and reserved network ranges.

## 6.2 Allowed Schemes

Only HTTP and HTTPS are accepted.

Other schemes are rejected.

This prevents users from attempting to use unsupported protocols.

## 6.3 Private and Reserved Addresses

The validator rejects private, loopback, link-local and reserved IP ranges.

Examples include:

```text
127.0.0.1
10.0.0.1
172.16.0.1
192.168.1.1
169.254.1.1
```

It also checks IPv6 addresses.

## 6.4 DNS Rebinding Consideration

A hostname can resolve to different IP addresses at different times.

Validating the hostname once and then allowing the HTTP client to resolve it independently can create a security gap.

TraceNest addresses this through its custom DNS resolver, which uses the same public-address validation logic.

The shared HTTP client also has connection reuse and TTL behavior, so DNS is not necessarily resolved for every individual request.

Network-level egress restrictions remain important for production deployments.

## 6.5 Why Not Simply Check Whether the URL Starts With HTTPS?

A URL beginning with HTTPS can still point to a private IP address.

For example:

```text
https://192.168.1.10/admin
```

The scheme alone does not establish that the destination is safe.

A proper validator must inspect the hostname and its resolved addresses.

---

# 7. Request Headers and Body Handling

## 7.1 Headers

HTTP headers provide metadata about a request.

Examples:

```http
Content-Type: application/json
Authorization: Bearer token
Accept: application/json
```

The API testing client accepts request headers and applies them when constructing the outbound request.

Headers are validated before execution.

Some headers are restricted because allowing users to override transport-level or connection-management behavior can create security and reliability problems.

## 7.2 Request Body

The request body is used by methods such as:

- POST
- PUT
- PATCH

Example:

```json
{
  "name": "TraceNest",
  "description": "API monitoring platform"
}
```

The body is sent to the destination endpoint using the configured HTTP client.

## 7.3 Request Body Size Limit

The API testing implementation enforces a maximum request body size of 2 MB.

This prevents excessively large request bodies from being sent through the testing service.

A size limit is important because user-controlled payloads can otherwise consume significant memory and network resources.

## 7.4 Why Not Create a DTO for Every Possible API Body?

TraceNest is a general-purpose API testing client.

It cannot know the request structure of every external API.

Therefore, the request body is represented as flexible data rather than as a fixed domain-specific Java object.

The receiving API defines the actual expected structure.

---

# 8. Response Handling

After the outbound request is executed, TraceNest captures the response.

The response information includes:

- HTTP status code.
- Response headers, where exposed by the implementation.
- Response body.
- Response time.
- Execution timestamp.
- Execution outcome.

## 8.1 HTTP Status Code

The status code indicates the result returned by the destination server.

Examples:

| Status | Meaning |
|---|---|
| 200 | OK |
| 201 | Created |
| 204 | No Content |
| 400 | Bad Request |
| 401 | Unauthorized |
| 403 | Forbidden |
| 404 | Not Found |
| 429 | Too Many Requests |
| 500 | Internal Server Error |
| 503 | Service Unavailable |

The API testing client should preserve the destination's actual status code.

A destination returning HTTP 500 is not the same as TraceNest failing to execute the request.

## 8.2 Response Body Limit

The API testing client limits the response body stored or returned by the execution flow to 2 MB.

This prevents a destination from returning an extremely large response and consuming excessive application resources.

The response can therefore be truncated when it exceeds the configured limit.

This is a deliberate trade-off between response inspection and resource protection.

## 8.3 Why Not Return an Unlimited Response?

Imagine an external endpoint returns a 500 MB response.

Loading the entire response into application memory could cause:

- Excessive memory usage.
- Long processing times.
- Increased garbage collection.
- Application instability.

A bounded response size makes the testing service more predictable.

## 8.4 Response Time Measurement

TraceNest measures how long the outbound request takes.

Conceptually:

```text
startTime = current time

execute HTTP request

endTime = current time

responseTime = endTime - startTime
```

The result is stored in milliseconds.

Response time is useful for comparing API behavior and identifying slow endpoints.

It measures the elapsed duration of the outbound operation from the application's perspective, not the destination server's internal processing time alone.

---

# 9. Saved Requests

Saved requests allow users to store reusable request configurations.

The entity is:

```text
entity/ApiSavedRequest.java
```

The database table is:

```text
api_saved_requests
```

A saved request can contain information such as:

- Request name.
- HTTP method.
- URL.
- Headers.
- Body.
- Associated collection.
- Owner.
- Creation and update timestamps.

The exact persisted fields are defined by the entity and migration.

## 9.1 Why Save Requests?

Suppose a developer frequently tests:

```http
GET https://api.example.com/users
```

Without saved requests, the developer must repeatedly enter:

- URL.
- HTTP method.
- Headers.
- Authentication details.

Saving the request allows the configuration to be reused.

## 9.2 Saved Request Lifecycle

```text
Create Saved Request
        |
        v
Validate Request Data
        |
        v
Associate Authenticated User
        |
        v
Associate Optional Collection
        |
        v
Save to PostgreSQL
        |
        v
Return Saved Request
```

## 9.3 Owner-Scoped Access

Saved requests are associated with their owner.

Private operations must retrieve them using the authenticated user's ID.

This prevents one user from modifying or deleting another user's saved request.

The implementation uses owner-scoped repository queries for this purpose.

## 9.4 Execute a Saved Request

A saved request is a stored configuration, not an execution result.

When the user executes it:

1. TraceNest retrieves the saved request.
2. It verifies ownership.
3. It prepares the execution configuration.
4. It invokes the request execution logic.
5. It records the execution result.

This separation allows the same saved request to be executed multiple times.

---

# 10. Collections

Collections allow developers to organize saved requests.

The entity is:

```text
entity/ApiRequestCollection.java
```

The database table is:

```text
api_request_collections
```

A collection can contain multiple saved requests.

Conceptually:

```text
Collection: User APIs
    |
    +-- Login
    |
    +-- Get User
    |
    +-- Update User
    |
    +-- Delete User
```

## 10.1 Why Collections?

As a project grows, developers may save many API requests.

Keeping all requests in one list becomes difficult to manage.

Collections provide logical grouping.

Examples:

- Authentication APIs.
- User Management APIs.
- Payment APIs.
- Product APIs.
- Development Environment APIs.

## 10.2 Collection Relationship

The relationship is:

```text
ApiRequestCollection
        |
        | One-to-Many
        |
ApiSavedRequest
```

A saved request can optionally belong to a collection according to the current schema and entity mapping.

The collection and saved request are separately persisted entities.

## 10.3 Ownership

Collections are owner-scoped.

When a user creates a collection, the authenticated user is associated with it.

When a user lists, updates or deletes collections, the service verifies ownership.

A collection ID supplied by another user must not be sufficient to access the collection.

## 10.4 Why Not Store All Requests as JSON Inside the Collection?

Storing the entire collection as one JSON object might initially appear simpler.

However, separate entities provide:

- Individual request retrieval.
- Independent updates.
- Better ownership checks.
- Easier querying.
- Better execution-history relationships.
- Relational integrity.

The relational design is more suitable for the current application.

---

# 11. Environments

Environments allow developers to define reusable variables.

The entity is:

```text
entity/ApiEnvironment.java
```

The database table is:

```text
api_environments
```

An environment stores a collection of key-value variables.

For example:

**Development environment**

```json
{
  "baseUrl": "http://localhost:8080",
  "apiToken": "development-token"
}
```

**Production environment**

```json
{
  "baseUrl": "https://api.example.com",
  "apiToken": "production-token"
}
```

The same saved request can be executed against different environments.

## 11.1 Why Are Environments Necessary?

Without environments, a developer might save separate requests for development, staging and production.

For example:

```text
GET http://localhost:8080/users
GET https://staging.example.com/users
GET https://api.example.com/users
```

This creates duplication.

With environments, the request can use:

```text
{{baseUrl}}/users
```

The selected environment supplies the value of `baseUrl`.

This makes requests reusable across environments.

## 11.2 Environment Variables

An environment is essentially a mapping:

```text
Variable Name -> Variable Value
```

Example:

| Variable | Value |
|---|---|
| baseUrl | https://staging.example.com |
| apiVersion | v1 |
| apiToken | staging-token |

The variable resolver uses these values during request preparation.

## 11.3 Variable Storage

Environment variables are stored as structured JSON text in the environment entity.

This is flexible because users can define different variables without requiring a new database column for each variable.

For example, one environment may contain:

```json
{
  "baseUrl": "https://api.example.com",
  "region": "ap-south-1"
}
```

Another may contain:

```json
{
  "baseUrl": "https://staging.example.com",
  "region": "us-east-1",
  "apiVersion": "v2"
}
```

The database schema does not need to change when users add a new variable.

---

# 12. Environment Variable Resolution

Variable resolution is an important part of request execution.

TraceNest supports placeholders in the form:

```text
{{variableName}}
```

For example:

```text
{{baseUrl}}/users
```

If the selected environment contains:

```json
{
  "baseUrl": "https://api.example.com"
}
```

The resolved URL becomes:

```text
https://api.example.com/users
```

## 12.1 Resolution Flow

```text
User Selects Environment
          |
          v
Retrieve Environment
          |
          v
Read Environment Variables
          |
          v
Prepare Request
          |
          v
Find {{variableName}} Placeholders
          |
          v
Replace With Environment Values
          |
          v
Validate Final Request
          |
          v
Execute HTTP Request
```

## 12.2 Why Resolve Variables Before URL Validation?

Consider:

```text
{{baseUrl}}/users
```

The placeholder itself is not a valid destination URL.

The actual destination becomes known only after variable resolution.

Therefore, the final URL must be validated after the environment values have been applied.

This is important for security.

A user must not be able to bypass URL validation by placing an unsafe destination inside an environment variable.

## 12.3 Variables in Different Request Fields

Variable resolution can make saved requests more reusable.

For example:

**URL**

```text
{{baseUrl}}/users
```

**Header**

```text
Authorization: Bearer {{apiToken}}
```

**Body**

```json
{
  "region": "{{region}}"
}
```

The service resolves placeholders using the selected environment before constructing the outbound request.

## 12.4 What Happens When a Variable Is Missing?

A missing variable should not silently produce an unintended destination or request value.

The request must be handled according to the resolver's missing-variable behavior.

When reviewing or extending this implementation, pay particular attention to:

- Whether unresolved placeholders are rejected.
- Whether empty values are allowed.
- Whether variable names are case-sensitive.
- Whether nested placeholders are supported.
- Whether replacement values are escaped appropriately for their context.

These are important edge cases for a variable resolver.

## 12.5 Why Not Use a Full Template Engine?

A full template engine would support more advanced expressions and conditional logic.

However, TraceNest currently needs simple key-value substitution.

A lightweight resolver is easier to understand and has a smaller feature and security surface.

If the product later needs complex request templating, a dedicated templating system could be considered.

---

# 13. Execution History

Every executed API request can produce a persisted execution record.

The entity is:

```text
entity/ApiRequestExecution.java
```

The database table is:

```text
api_request_executions
```

The execution record captures the outcome of a particular request attempt.

Important information includes:

- Associated saved request.
- HTTP method.
- Request URL.
- Response status.
- Response body.
- Response time.
- Execution timestamp.
- Error information, where applicable.

The exact field definitions are available in the entity and V1 migration.

## 13.1 Why Separate Execution History From Saved Requests?

A saved request describes a reusable configuration.

An execution describes one actual attempt.

For example:

```text
Saved Request: Get Users

Execution 1 -> 200 OK -> 120 ms
Execution 2 -> 500 Error -> 450 ms
Execution 3 -> 200 OK -> 95 ms
```

The saved request remains the same while each execution produces a separate record.

If execution details were stored directly in the saved request, each new execution would overwrite the previous result.

A separate entity preserves history.

## 13.2 Execution History Relationship

```text
ApiSavedRequest
       |
       | One-to-Many
       |
ApiRequestExecution
```

One saved request can have many execution records.

The execution entity also stores an environment ID as a UUID value rather than as a JPA relationship to `ApiEnvironment`.

This is an implementation detail worth understanding when discussing the database design.

## 13.3 Bounded Execution History

The repository uses a bounded recent-history query equivalent to:

```java
findTop20BySavedRequest_IdAndSavedRequest_Owner_IdOrderByExecutedAtDesc(
    savedRequestId,
    ownerId
)
```

This returns the latest 20 executions for a saved request belonging to the authenticated owner.

## 13.4 Why Only the Latest 20?

Execution history can grow continuously.

Returning every execution would create unnecessarily large responses.

A bounded query provides recent history without loading the entire execution table.

Pagination can be introduced if deeper history becomes necessary.

## 13.5 Execution History Flow

```text
Saved Request
      |
      v
Execute Request
      |
      v
Receive HTTP Result
      |
      v
Build Execution Record
      |
      v
Associate Saved Request
      |
      v
Associate Environment ID
      |
      v
Save ApiRequestExecution
      |
      v
Return Execution Result
```

## 13.6 Manual Request Versus Saved Request Execution

There are two different concepts:

**Manual request execution**

The user provides request information and executes it directly.

**Saved request execution**

The user retrieves an existing saved request and executes its stored configuration.

Execution history is associated with saved requests where the implementation has a saved-request relationship.

A manual request that has not been saved should not automatically be described as having a saved-request history record.

---

# 14. Owner-Scoped Data Access

The API testing module supports multiple users.

A user must only be able to access their own:

- Saved requests.
- Collections.
- Environments.
- Execution history.

The authenticated user ID is obtained from the security context.

Repository methods use owner-scoped queries.

Examples of the query pattern include:

```java
findAllByOwner_Id(...)
```

```java
findByIdAndOwner_Id(...)
```

```java
findTop20BySavedRequest_IdAndSavedRequest_Owner_IdOrderByExecutedAtDesc(...)
```

The exact repository method names should be checked against the source code when making changes.

## 14.1 Why Not Trust the Owner ID From the Request Body?

Suppose a client sends:

```json
{
  "name": "My Request",
  "ownerId": "another-user-id"
}
```

If the backend trusts this field, a user could attempt to create or manipulate records belonging to another account.

Instead, the backend determines the owner from the authenticated JWT security context.

The client does not get to choose the owner.

## 14.2 Ownership Flow

```text
Authenticated Request
        |
        v
JWT Authentication Filter
        |
        v
Security Context
        |
        v
Get Authenticated User ID
        |
        v
Service Layer
        |
        v
Owner-Scoped Repository Query
        |
        v
Return Only Authorized Data
```

This is a critical multi-user security boundary.

---

# 15. Why Store Headers and Variables as JSON Text?

The database uses text fields for flexible structured data such as request headers and environment variables.

For example, request headers may be:

```json
{
  "Content-Type": "application/json",
  "Authorization": "Bearer token"
}
```

Environment variables may be:

```json
{
  "baseUrl": "https://api.example.com",
  "apiToken": "secret"
}
```

## Advantages

- Flexible key-value structures.
- No need for a database column for each header.
- Easy serialization and deserialization.
- Different users can define different variables.
- Request configuration remains adaptable.

## Trade-offs

Storing JSON as text has disadvantages:

- Database-level JSON validation is limited.
- Querying individual keys is less convenient.
- Indexing individual properties is harder.
- Application code must parse and validate the data.

PostgreSQL JSONB could be considered in a future migration if database-side JSON querying becomes important.

The current design favors straightforward persistence and application-side processing.

---

# 16. Error Handling

API testing involves communication with external systems.

Errors can occur at multiple stages.

## 16.1 Validation Errors

Examples:

- Invalid URL.
- Unsupported HTTP method.
- Invalid header.
- Oversized request body.
- Invalid environment reference.
- Invalid request configuration.

These should be rejected before the outbound request is executed.

## 16.2 Connection Errors

Examples:

- DNS resolution failure.
- Connection refused.
- Connection timeout.
- Destination unavailable.

These are execution failures rather than HTTP responses from the destination.

## 16.3 HTTP Error Responses

An external API may return:

```http
HTTP/1.1 404 Not Found
```

or:

```http
HTTP/1.1 500 Internal Server Error
```

These are valid HTTP responses.

They should be represented as destination response results rather than confused with an internal TraceNest exception.

This distinction matters because the purpose of an API testing tool is to show the actual response, including error responses.

## 16.4 Global Exception Handling

TraceNest has a global exception handler.

It handles application-level exceptions and returns consistent error responses.

However, an HTTP 404 returned by an external destination is not automatically the same as a TraceNest endpoint returning 404.

The service must preserve that distinction.

---

# 17. Important Design Decisions and Trade-offs

## 17.1 Why a Separate Execution Service?

Request execution involves outbound networking, validation, timing and persistence.

Keeping it in a service separates this logic from controller responsibilities.

## 17.2 Why Apache HttpClient Instead of Creating a New Client Every Time?

The shared client supports connection pooling and centralized configuration.

It avoids repeatedly creating independent clients and makes security and timeout configuration easier to manage.

## 17.3 Why Store Saved Requests Separately From Executions?

A saved request is reusable configuration.

An execution is an individual attempt.

Separating them preserves history and allows repeated execution without overwriting configuration.

## 17.4 Why Use Collections?

Collections organize requests by feature or project area.

They improve usability without requiring a complex folder hierarchy.

## 17.5 Why Use Environments?

Environments prevent duplication of requests across development, staging and production.

A single request can be reused with different variable values.

## 17.6 Why Use Simple Variable Substitution?

The current requirement is key-value replacement.

A simple resolver avoids the complexity and security concerns of a full expression or scripting engine.

## 17.7 Why Bound History Queries?

Unbounded history queries can become expensive as the number of executions grows.

Returning the latest 20 records controls response size and database work.

## 17.8 Why Limit Request and Response Bodies?

The API testing client accepts arbitrary external payloads.

Explicit limits protect application memory and prevent oversized requests and responses from consuming excessive resources.

---

# 18. Known Limitations and Future Improvements

The current implementation provides the core API testing workflow. The following are possible future improvements, not features that should be assumed to exist already.

## 18.1 Pagination

Current recent-history queries are bounded.

A future version could add pagination for:

- Saved requests.
- Collections.
- Environments.
- Execution history.

## 18.2 Request Import and Export

Future support could include importing and exporting API collections using common formats.

This would make it easier to migrate requests from other API clients.

## 18.3 Authentication Helpers

Future improvements could provide reusable authentication configuration for:

- Bearer tokens.
- Basic authentication.
- API keys.
- OAuth 2.0.

The current flexible header mechanism can already support manually supplied authorization headers.

## 18.4 Secret Masking

Environment values may contain credentials.

A production-grade client should avoid exposing secrets unnecessarily in:

- API responses.
- Logs.
- Execution history.
- Error messages.
- Exported collections.

## 18.5 Environment Variable Encryption

Environment variables are currently stored as structured JSON text.

A future improvement could encrypt sensitive environment values at rest.

## 18.6 Response Formatting

Future improvements could include:

- JSON formatting.
- Syntax highlighting.
- XML formatting.
- Search within response bodies.
- Response size indicators.

## 18.7 Request Cancellation

Long-running requests could support explicit cancellation.

This would require coordinated handling of the outbound HTTP operation and the client request lifecycle.

## 18.8 Execution Limits

A production deployment should consider:

- Per-user execution limits.
- Maximum concurrent requests.
- Request quotas.
- Rate limiting for outbound operations.
- Maximum response processing time.

## 18.9 SSRF Defense in Depth

The existing URL safety validator and custom DNS resolver provide application-level protections.

A production deployment should also restrict network egress.

This is important because application validation alone cannot guarantee that every possible internal or sensitive destination is unreachable.

---

# 19. Testing Checklist

## 19.1 API Request Execution

- [ ] Execute a GET request.
- [ ] Execute a POST request.
- [ ] Execute a PUT request.
- [ ] Execute a PATCH request.
- [ ] Execute a DELETE request.
- [ ] Send custom headers.
- [ ] Send a JSON request body.
- [ ] Verify the destination response status.
- [ ] Verify the response body.
- [ ] Verify response time.
- [ ] Verify timeout behavior.
- [ ] Verify connection failure handling.
- [ ] Verify HTTP 4xx responses are represented correctly.
- [ ] Verify HTTP 5xx responses are represented correctly.
- [ ] Verify the 2 MB request body limit.
- [ ] Verify the 2 MB response body limit.

## 19.2 URL Validation

- [ ] Test a valid HTTP URL.
- [ ] Test a valid HTTPS URL.
- [ ] Test localhost.
- [ ] Test loopback IP addresses.
- [ ] Test private IPv4 addresses.
- [ ] Test private IPv6 addresses.
- [ ] Test reserved IP addresses.
- [ ] Test unsupported URL schemes.
- [ ] Test invalid URLs.
- [ ] Test restricted ports.
- [ ] Test a hostname resolving to a private address.
- [ ] Confirm redirects are not followed.

## 19.3 Saved Requests

- [ ] Create a saved request.
- [ ] List saved requests.
- [ ] Retrieve a saved request.
- [ ] Update a saved request.
- [ ] Delete a saved request.
- [ ] Confirm owner association.
- [ ] Confirm one user cannot access another user's saved request.
- [ ] Execute a saved request.

## 19.4 Collections

- [ ] Create a collection.
- [ ] List collections.
- [ ] Retrieve a collection.
- [ ] Update a collection.
- [ ] Delete a collection.
- [ ] Associate a saved request with a collection.
- [ ] Confirm ownership checks.
- [ ] Confirm another user cannot access the collection.

## 19.5 Environments

- [ ] Create an environment.
- [ ] Add multiple variables.
- [ ] List environments.
- [ ] Retrieve an environment.
- [ ] Update environment variables.
- [ ] Delete an environment.
- [ ] Confirm ownership checks.
- [ ] Confirm another user cannot access the environment.

## 19.6 Variable Resolution

- [ ] Resolve a variable in the URL.
- [ ] Resolve a variable in a header.
- [ ] Resolve a variable in a request body.
- [ ] Use different environments with the same request.
- [ ] Test a missing variable.
- [ ] Test empty variable values.
- [ ] Test variable names with different casing.
- [ ] Confirm the final resolved URL is validated.
- [ ] Confirm unsafe environment URLs are rejected.

## 19.7 Execution History

- [ ] Execute a saved request multiple times.
- [ ] Confirm each execution is persisted.
- [ ] Confirm response time is stored.
- [ ] Confirm response status is stored.
- [ ] Confirm execution timestamps.
- [ ] Confirm latest 20 executions are returned.
- [ ] Confirm history is ordered newest first.
- [ ] Confirm owner-scoped history access.

---

# 20. Interview-Ready Questions and Answers

## Q1. Explain the API Testing module in TraceNest.

**Answer:**

The API Testing module allows users to execute HTTP requests against external APIs. Users can configure the method, URL, headers and body, and inspect the response status, response body and response time. They can save reusable requests, organize them into collections, use environments for variable substitution and review execution history.

## Q2. How does request execution work internally?

**Answer:**

The controller receives the request configuration and delegates to the service. The service validates the input, resolves environment variables, validates the final URL, constructs the outbound HTTP request and executes it using the shared Apache HttpClient. It captures the response and execution time, persists execution history when applicable, and returns the result.

## Q3. Why did you use Apache HttpClient?

**Answer:**

We needed centralized outbound HTTP configuration with connection pooling, custom DNS resolution, timeouts, redirect control and retry control. Apache HttpClient 5 provides these capabilities and allows us to reuse a shared connection manager instead of creating a separate client for every request.

## Q4. What is connection pooling?

**Answer:**

Connection pooling means maintaining reusable HTTP connections instead of repeatedly establishing new connections. It reduces connection setup overhead and makes outbound request handling more efficient. In TraceNest, the shared HTTP client uses a connection manager with configured total and per-route connection limits.

## Q5. Why are timeouts important?

**Answer:**

External servers may become slow or unresponsive. Without timeouts, requests could occupy application resources indefinitely. TraceNest configures connection, socket, response and connection-lease timeouts to keep outbound operations bounded.

## Q6. Why disable automatic redirects?

**Answer:**

A user-provided URL could redirect to another destination. If redirects were followed automatically, the HTTP client might contact a host that was not explicitly validated. Disabling redirects helps preserve the destination validation boundary.

## Q7. Why disable automatic retries?

**Answer:**

Some HTTP requests have side effects. Retrying a POST request automatically could create duplicate operations if the first request was processed but its response was lost. We disable automatic retries so the execution result is explicit.

## Q8. What is SSRF?

**Answer:**

Server-Side Request Forgery occurs when an attacker tricks a server into making requests to unintended destinations, such as internal services or cloud metadata endpoints. Since TraceNest accepts user-provided URLs, we validate URL schemes, hostnames and resolved IP addresses and use a custom DNS resolver. Network-level egress restrictions are also important in production.

## Q9. Why validate the resolved IP address instead of only the hostname?

**Answer:**

A hostname can resolve to a private or reserved IP address. Checking only the hostname or URL scheme does not guarantee the destination is safe. We inspect resolved addresses and reject unsafe ranges.

## Q10. What is a saved request?

**Answer:**

A saved request is a reusable HTTP request configuration containing details such as method, URL, headers and body. It allows developers to execute the same request repeatedly without entering all its details again.

## Q11. Why separate saved requests from execution history?

**Answer:**

A saved request represents configuration, while execution history represents individual attempts. The same request can produce different responses over time. Keeping executions in a separate table preserves each result without overwriting the saved configuration.

## Q12. What are collections?

**Answer:**

Collections organize saved requests into logical groups. For example, authentication requests, user management requests and payment requests can be kept in separate collections. This makes a large number of saved requests easier to manage.

## Q13. What are environments?

**Answer:**

Environments store reusable key-value variables. A developer can define different base URLs and tokens for development, staging and production. The same saved request can then be reused across environments by referencing placeholders such as `{{baseUrl}}`.

## Q14. Explain variable resolution.

**Answer:**

When a request is executed with an environment selected, the service reads its key-value variables and replaces placeholders in the request configuration. For example, `{{baseUrl}}/users` becomes `https://api.example.com/users`. The resolved destination is then validated before outbound execution.

## Q15. Why validate the URL after variable resolution?

**Answer:**

The original URL may contain a placeholder rather than a real hostname. The final destination is only known after the environment variable has been substituted. Validating after resolution prevents an unsafe URL from bypassing URL validation through an environment variable.

## Q16. Why store environment variables as JSON?

**Answer:**

Different users and environments can have different variables. Storing them as JSON text provides a flexible key-value structure without requiring a database column for every possible variable. The trade-off is that the application must parse and validate the JSON.

## Q17. Why limit request and response body sizes?

**Answer:**

The testing client sends requests to arbitrary external APIs. An extremely large request or response could consume excessive memory and affect application stability. We enforce a 2 MB limit for request bodies and response bodies.

## Q18. How do you measure response time?

**Answer:**

We record the time immediately before executing the outbound request and calculate the elapsed time after the response is received. The duration is stored in milliseconds. It represents the elapsed time observed by TraceNest.

## Q19. How do you ensure one user cannot access another user's saved requests?

**Answer:**

The authenticated user ID is obtained from the Spring Security context. Repository queries include the owner ID when retrieving, updating or deleting user-owned records. We do not trust an owner ID supplied by the client.

## Q20. Why return only the latest 20 executions?

**Answer:**

Execution history can grow continuously. Returning all records would make responses larger and database queries more expensive. We return a bounded number of recent executions and can introduce pagination when deeper history is required.

## Q21. What happens when an external API returns HTTP 500?

**Answer:**

HTTP 500 is a response from the destination server. It should be represented as the destination's actual response status rather than treated as an internal TraceNest server error. This distinction is important in an API testing tool because developers need to inspect failed HTTP responses too.

## Q22. What would you improve in this module?

**Answer:**

I would add pagination, request import/export, more authentication helpers, secret masking, encryption for sensitive environment values, request cancellation, response formatting and execution quotas. I would also strengthen production egress controls and consider more advanced request templating if the product required it.

---

# 21. Source Files to Review

Read the implementation in this order.

## API Request Execution

1. `service/ApiTestingService.java`
2. The API testing controller that delegates to `ApiTestingService`
3. The API testing request and response DTOs
4. `security/UrlSafetyValidator.java`
5. `config/OutboundHttpClientConfig.java`
6. `security/ValidatedDnsResolver.java`

## Saved Requests

7. `entity/ApiSavedRequest.java`
8. `repository/ApiSavedRequestRepository.java`
9. The saved request service
10. The saved request controller
11. Saved request DTOs

## Collections

12. `entity/ApiRequestCollection.java`
13. `repository/ApiRequestCollectionRepository.java`
14. The collection service
15. The collection controller
16. Collection DTOs

## Environments

17. `entity/ApiEnvironment.java`
18. `repository/ApiEnvironmentRepository.java`
19. The environment service
20. The environment controller
21. Environment DTOs

## Execution History

22. `entity/ApiRequestExecution.java`
23. `repository/ApiRequestExecutionRepository.java`
24. The execution-history controller and service
25. Execution-history DTOs

## Database

26. `src/main/resources/db/migration/V1__initial_schema.sql`

---

# 22. Final Mental Model

Remember this module as four connected responsibilities.

## 1. Execute Requests

`ApiTestingService`

Validates and executes outbound HTTP requests and captures the response.

## 2. Save and Organize Requests

`ApiSavedRequest` and `ApiRequestCollection`

Store reusable request configurations and organize them into logical groups.

## 3. Configure Environments

`ApiEnvironment`

Stores reusable key-value variables that can be substituted into requests.

## 4. Preserve Execution History

`ApiRequestExecution`

Stores individual execution results so users can inspect previous attempts.

The complete flow:

```text
Create or Configure Request
          |
          v
Select Environment
          |
          v
Resolve Variables
          |
          v
Validate Final URL
          |
          v
Validate Headers and Body
          |
          v
Execute Using Apache HttpClient
          |
          v
Receive External API Response
          |
          v
Capture Status, Body and Duration
          |
          v
Persist Execution History
          |
          v
Inspect Result
```

The most important architectural distinction is:

**Saved requests represent reusable configuration. Collections organize those configurations. Environments provide reusable variables. Executions represent individual HTTP attempts and their results.**

---

**End of Document 07 — API Testing Client, Collections, Saved Requests and Environments**
