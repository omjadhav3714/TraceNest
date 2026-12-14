
# TraceNest Backend — Document 04
# Authentication, JWT and Security

**Technology Stack:** Java 17, Spring Boot 4.2.0, Spring Security, PostgreSQL, Apache HttpClient 5

---

# 1. Purpose and Scope

This document explains how TraceNest secures its backend through authentication, authorization, password hashing, JWT validation, rate limiting and SSRF protection.

There are two major security directions:

1. **Inbound Security:** Protects TraceNest APIs from unauthorized users.
2. **Outbound Security:** Protects TraceNest infrastructure when it makes HTTP requests to URLs supplied by users.

These are separate responsibilities.

For example, a valid JWT proves who is making an API request. It does not prove that a URL submitted in that request is safe for the server to contact.

---

# 2. Security Package Structure

The security implementation is distributed across multiple packages.

| Package | Class | Responsibility |
|---|---|---|
| controller | AuthController | Exposes registration and login endpoints |
| service | AuthService | Coordinates authentication workflows |
| service | UserAccountService | Handles account-related operations |
| service | JwtService | Generates and validates JWTs |
| config | SecurityConfig | Configures Spring Security, filters and password encoding |
| security | JwtAuthenticationFilter | Validates bearer tokens and establishes authentication |
| security | RateLimitFilter | Limits login and registration requests |
| repository | UserAccountRepository | Retrieves account information |
| entity | UserAccount | Represents a registered user |
| security | UrlSafetyValidator | Validates outbound URLs and IP addresses |
| security | ValidatedDnsResolver | Integrates DNS validation with Apache HttpClient |
| config | OutboundHttpClientConfig | Configures the shared outbound HTTP client |

## 2.1 Why Separate These Classes?

We follow separation of concerns.

- Controllers handle HTTP requests and responses.
- Services implement business workflows.
- Repositories handle database access.
- Security classes handle authentication and request protection.
- Configuration classes define framework-level behavior.

This keeps security logic reusable instead of scattering it across controllers.

---

# 3. User Account and Password Storage

## 3.1 UserAccount Entity

The `UserAccount` entity maps to the `user_accounts` table.

| Field | Purpose |
|---|---|
| id | UUID primary key |
| email | Unique login identifier |
| passwordHash | Encoded password |
| role | User's application role |
| createdAt | Account creation timestamp |

The default account role is `USER`.

The database has a unique constraint on email.

This is important because application-level duplicate checks alone cannot prevent two simultaneous registration requests from attempting to create the same email address.

The database constraint remains the final integrity protection.

## 3.2 Why BCrypt?

TraceNest uses:

```java
new BCryptPasswordEncoder(12)
```

BCrypt is a password-hashing algorithm designed to make password guessing computationally expensive.

Consider two approaches:

### SHA-256

- Designed to be fast.
- Useful for general-purpose hashing.
- Fast computation also makes large-scale password guessing easier.

### BCrypt

- Designed specifically for password storage.
- Uses a salt.
- Supports a configurable computational work factor.
- Makes password guessing more expensive.

TraceNest uses BCrypt with strength 12.

### Registration Behavior

The submitted password is encoded before persistence.

Conceptually:

```java
String encodedPassword = passwordEncoder.encode(rawPassword);
```

The encoded result is stored in `passwordHash`.

The original password must never be stored in the database.

### Login Behavior

During login, the password encoder compares the submitted password against the stored hash:

```java
passwordEncoder.matches(rawPassword, storedPasswordHash);
```

We do not decrypt passwords because password hashes are not intended to be decrypted.

## 3.3 Why Not Encrypt Passwords?

Encryption is reversible when the encryption key is available.

Password storage should not require retrieving the original password. One-way password hashing is therefore the appropriate approach.

---

# 4. User Registration Flow

The registration endpoint is:

```http
POST /api/auth/register
```

The controller delegates the operation to the authentication/account service.

## 4.1 Registration Sequence

```text
Client
  |
  | POST /api/auth/register
  v
AuthController
  |
  v
AuthService
  |
  +--> Validate registration request
  |
  +--> Check whether email already exists
  |
  +--> Encode password using BCrypt
  |
  +--> Create UserAccount
  |
  +--> Assign default USER role
  |
  +--> Save through UserAccountRepository
  |
  v
Return registration response
```

## 4.2 Duplicate Email Handling

If an account already exists with the submitted email, the backend returns:

```http
409 Conflict
```

This indicates that the requested operation conflicts with existing account data.

## 4.3 Why Use Both Application and Database Validation?

The application-level check provides a meaningful error response.

The database unique constraint protects against concurrent registration requests.

For example:

1. Request A checks whether an email exists.
2. Request B checks the same email.
3. Both checks return false.
4. Both attempt insertion.

Without a database constraint, duplicate records could be created.

The database constraint prevents that situation.

## 4.4 Security Consideration

Never log registration request bodies because they contain passwords.

---

# 5. User Login Flow

The login endpoint is:

```http
POST /api/auth/login
```

## 5.1 Login Sequence

```text
Client
  |
  | Email + Password
  v
AuthController
  |
  v
AuthService
  |
  +--> Find account by email
  |
  +--> Retrieve stored BCrypt hash
  |
  +--> Compare submitted password
  |
  +--> Invalid credentials?
  |       |
  |       +--> Return 401 Unauthorized
  |
  +--> Valid credentials
          |
          v
       JwtService
          |
          v
       Generate signed JWT
          |
          v
       AuthResponse
```

If credentials are invalid, TraceNest returns:

```http
401 Unauthorized
```

The error should remain generic so that an attacker cannot easily determine whether an email address is registered.

## 5.2 Successful Login

The backend generates a JWT and returns it through the authentication response.

The client includes that token in subsequent protected requests.

Example:

```http
GET /api/monitors
Authorization: Bearer <JWT_TOKEN>
```

A bearer token is effectively a credential. Anyone possessing it may be able to use it until it expires or another validation mechanism rejects it.

Never:

- Store tokens in source code.
- Print tokens in logs.
- Put tokens in URL query parameters.
- Share tokens in screenshots.
- Send tokens over untrusted plaintext connections.

---

# 6. JWT Architecture

## 6.1 What Is JWT?

JWT stands for JSON Web Token.

It is a compact token format used to transfer claims between parties.

A signed JWT generally contains three sections:

```text
HEADER.PAYLOAD.SIGNATURE
```

### Header

Contains token metadata, including the signing algorithm.

### Payload

Contains claims such as the subject and expiry information.

### Signature

Allows the backend to verify that the token has not been modified.

**Important:** A signed JWT is not automatically encrypted.

Anyone who obtains the token can generally decode and read its payload. Therefore, passwords and confidential information must never be stored inside JWT claims.

## 6.2 JWT Configuration

TraceNest uses external configuration:

```properties
tracenest.jwt.secret=${JWT_SECRET}
tracenest.jwt.expiration-ms=${JWT_EXPIRATION_MS:86400000}
```

Explanation:

| Property | Purpose |
|---|---|
| JWT_SECRET | Signing secret supplied externally |
| JWT_EXPIRATION_MS | Token expiration duration |
| Default expiration | 86,400,000 milliseconds |

The default duration is:

```text
86,400,000 ms = 24 hours
```

The signing secret has no hard-coded fallback.

This is important because secrets should not be committed to Git or embedded directly in application source code.

## 6.3 JwtService Responsibilities

`JwtService` centralizes token generation and validation.

Its responsibilities include:

1. Generating a signed JWT after successful authentication.
2. Including the necessary identity claims.
3. Setting issue and expiration times.
4. Signing the token using the configured secret.
5. Parsing and validating incoming tokens.
6. Rejecting malformed, invalid or expired tokens.

Centralizing JWT operations avoids duplicating token logic across controllers and services.

### Why Not Generate JWTs Inside AuthController?

Controllers should coordinate HTTP communication, not implement token cryptography.

Separating JWT operations makes the implementation easier to test, maintain and reuse.

## 6.4 JWT Expiration

The default expiration is 24 hours.

A longer duration improves convenience but increases the time a stolen token might remain usable.

A shorter duration improves security but requires users to authenticate more frequently unless a refresh-token mechanism exists.

The current design uses token expiry and validation. Do not assume that immediate per-token revocation or refresh-token rotation exists unless those features are separately implemented.

---

# 7. JWT Authentication Filter

The `JwtAuthenticationFilter` is one of the most important classes in the authentication architecture.

Its job is to inspect incoming requests and establish the authenticated user in Spring Security.

## 7.1 Request Flow

```text
Incoming HTTP Request
        |
        v
JwtAuthenticationFilter
        |
        v
Read Authorization Header
        |
        v
Bearer Token Present?
        |
        +---- No
        |      |
        |      v
        |   Continue Filter Chain
        |   (Protected routes still require authentication)
        |
        +---- Yes
               |
               v
          Extract JWT
               |
               v
          Validate JWT
               |
               v
          Resolve Account
               |
               v
          Account Exists?
               |
               v
          Establish Authentication
          in SecurityContext
               |
               v
          Continue Filter Chain
```

## 7.2 Authorization Header

The client sends:

```http
Authorization: Bearer <JWT_TOKEN>
```

The filter extracts the token from this header.

## 7.3 Token Validation

The filter delegates validation to `JwtService`.

Invalid, malformed or expired tokens must not establish an authenticated principal.

## 7.4 Account Lookup

TraceNest also checks whether the corresponding account exists.

This is important because a JWT may still be cryptographically valid even if the account has subsequently been removed.

## 7.5 Database Role

The implementation uses the role stored in the database rather than trusting a role value supplied by the client.

This ensures that current account role information governs the authenticated request.

## 7.6 SecurityContext

After successful validation, the filter establishes authentication in Spring Security's `SecurityContext`.

Other components can then access the authenticated identity.

For example, a service can obtain the current user through:

```java
SecurityContextHolder.getContext().getAuthentication();
```

This is how protected business operations identify the caller.

---

# 8. Spring Security Configuration

The `SecurityConfig` class defines the security behavior for the backend.

It configures:

- Password encoding.
- Stateless request handling.
- Public endpoints.
- Protected endpoints.
- Custom filter placement.
- Authentication failure behavior.

## 8.1 Stateless Session Management

TraceNest uses:

```java
.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
```

This means Spring Security does not rely on an HTTP session to remember the authenticated user.

Instead, each protected request carries a bearer token.

### Why Stateless?

TraceNest is a REST API intended to be consumed by independent clients, including mobile and web applications.

Stateless authentication avoids requiring a server-side login session for every client.

### Why Not Traditional Session Authentication?

Traditional session authentication usually requires the server to maintain session state and the client to send a session cookie.

JWT authentication fits the API-oriented architecture more naturally.

## 8.2 CSRF Configuration

TraceNest disables CSRF protection for its stateless bearer-token API.

CSRF primarily protects against unwanted browser requests that automatically attach credentials such as cookies.

A bearer-token API that expects an explicit Authorization header has a different threat model.

If TraceNest later adopts cookie-based authentication, the CSRF decision must be reviewed again.

## 8.3 Public Endpoints

The current security configuration permits the following route groups without user JWT authentication:

| Endpoint | Reason |
|---|---|
| Swagger UI | API documentation |
| OpenAPI paths | API specification |
| POST /api/auth/register | Account creation |
| POST /api/auth/login | Authentication |
| POST /api/webhooks/* | External webhook delivery |
| PUT /api/webhooks/* | Configured webhook receiver behavior |
| PATCH /api/webhooks/* | Configured webhook receiver behavior |

All remaining requests require authentication.

### Why Are Webhook Receiver Routes Public?

External systems need to send webhook events to TraceNest.

They cannot be expected to log in using a TraceNest user account before every webhook delivery.

Therefore, webhook receiver routes are intentionally accessible without a user JWT.

However, public webhook delivery does not mean webhook management operations should be public.

Webhook authenticity should be handled through appropriate endpoint secrets, provider signatures or HMAC verification where supported.

## 8.4 Custom Filter Placement

Both custom filters are added before:

```java
UsernamePasswordAuthenticationFilter
```

The two filters are:

- `RateLimitFilter`
- `JwtAuthenticationFilter`

This allows the custom logic to execute as part of Spring Security's request-processing pipeline.

### Why Disable Independent Servlet Registration?

The configuration also disables the independent servlet registration of `RateLimitFilter` using a `FilterRegistrationBean`.

Without this, the filter could be registered both as a servlet filter and through Spring Security, potentially causing duplicate execution.

This is an important Spring Boot configuration detail.

---

# 9. Authentication Versus Authorization

These concepts are frequently confused in interviews.

**Authentication** answers:

> Who is making this request?

**Authorization** answers:

> Is this user allowed to access this resource?

A valid JWT authenticates a caller.

It does not automatically grant access to every resource in the database.

TraceNest implements owner-based authorization across its user-owned modules.

These include:

- API monitors.
- Saved requests.
- Request collections.
- Environments.
- Webhook endpoints.
- Webhook events.
- Execution history.
- Analytics.
- Incident and notification data where ownership applies.

## 9.1 Owner-Scoped Repository Queries

Consider two users:

- User A owns Monitor X.
- User B owns Monitor Y.

If User B knows the UUID of Monitor X, they should still not be able to access it.

The backend must scope resource retrieval by both resource ID and owner ID.

Conceptually:

```sql
SELECT *
FROM api_monitors
WHERE id = :monitorId
AND user_id = :authenticatedUserId;
```

The exact query may be implemented through Spring Data JPA methods rather than handwritten SQL.

The important point is the ownership condition.

## 9.2 Why Not Rely on UUIDs?

UUIDs make identifiers harder to guess than sequential numeric IDs.

However, UUIDs are not authorization mechanisms.

If a UUID is leaked, the application must still reject unauthorized access.

## 9.3 Why Not Rely on Frontend Validation?

Frontend checks improve user experience but cannot enforce security.

An attacker can bypass the frontend and call the backend directly using Postman, curl or a custom script.

Therefore, authorization must always be enforced by the backend.

---

# 10. Rate Limiting

TraceNest implements rate limiting through:

```text
security/RateLimitFilter.java
```

The filter protects public authentication endpoints.

## 10.1 Current Implementation

| Property | Value |
|---|---|
| Protected operations | Login and registration |
| HTTP methods | POST |
| Maximum requests | 5 |
| Time window | 60 seconds |
| Storage | ConcurrentHashMap |
| Rate-limit key | Remote IP + request path |
| Rejection status | 429 |
| Retry header | Retry-After |
| Cleanup | Stale windows evicted every 100 requests |

## 10.2 Why Rate Limiting?

Without rate limiting, an attacker could send thousands of login requests in an attempt to guess passwords.

Rate limiting reduces the volume of requests that can be made during a given period.

It also helps protect authentication endpoints from accidental or malicious request floods.

## 10.3 How the Implementation Works

```text
Incoming Request
      |
      v
RateLimitFilter
      |
      v
Is this POST Login or Register?
      |
      +---- No --> Continue
      |
      +---- Yes
              |
              v
       Identify Remote IP
              |
              v
       Build IP + Path Key
              |
              v
       Check Request Counter
              |
              +---- Below Limit
              |        |
              |        v
              |     Increment Counter
              |        |
              |        v
              |     Continue
              |
              +---- Limit Reached
                       |
                       v
                Return 429
                Retry-After
```

## 10.4 Why ConcurrentHashMap?

The application may receive requests from multiple threads simultaneously.

`ConcurrentHashMap` supports concurrent access and modification without requiring the application to manually synchronize every map operation.

It is appropriate for a simple single-instance implementation.

## 10.5 Limitations

The current implementation is process-local.

This means:

1. Each application instance maintains separate counters.
2. Restarting the backend clears the counters.
3. Multiple application instances do not share limits.
4. An attacker may distribute traffic across multiple IP addresses.
5. Reverse-proxy configuration can affect the remote IP observed by the application.

For production deployment across multiple instances, a shared rate-limiting mechanism is preferable.

Redis or an API gateway could be introduced later.

Forwarded IP headers should only be trusted when requests come through known, trusted proxies.

---

# 11. SSRF Protection

The current implementation provides application-level SSRF protection.

SSRF stands for **Server-Side Request Forgery**.

It occurs when an attacker tricks a server into making HTTP requests to destinations that should not be accessible through that server.

This is particularly relevant to TraceNest because users can submit URLs for:

- API monitoring.
- API testing.
- HTTP request execution.

The backend must make outbound requests to those URLs.

That creates a potential security risk.

## 11.1 Example Attack

Suppose an attacker creates an API monitor with a URL pointing to an internal server.

For example:

```text
http://127.0.0.1:8080/internal
```

If TraceNest blindly contacts this URL, the request originates from the TraceNest server.

The attacker may therefore use TraceNest as a way to reach internal resources.

Other dangerous destinations include:

- Private network addresses.
- Loopback addresses.
- Link-local addresses.
- Cloud metadata endpoints.
- Internal infrastructure services.

## 11.2 UrlSafetyValidator

The primary URL validation logic lives in:

```text
security/UrlSafetyValidator.java
```

The validator performs several checks.

### URL Scheme Validation

Only HTTP and HTTPS are accepted.

Other schemes are rejected.

### Host Validation

The validator rejects:

- Missing hostnames.
- Localhost.
- Local/internal/test-style hostnames.
- User-info components.
- URL fragments.

The implementation also rejects hostname suffixes such as:

```text
.localhost
.local
.internal
.test
.invalid
.example
```

### Port Validation

Only these ports are accepted:

- Port 80.
- Port 443.
- Unspecified/default port.

Other ports are rejected.

This reduces the possibility of accessing arbitrary services running on unexpected ports.

## 11.3 DNS Resolution Validation

Checking the hostname alone is not sufficient.

Consider:

```text
https://some-domain.example
```

The hostname might look public, but DNS could resolve it to a private IP address.

Therefore, TraceNest resolves the hostname and validates the resulting IP addresses.

The method:

```java
resolvePublicAddresses(String host)
```

performs DNS resolution and checks the returned addresses.

If no addresses are returned, validation fails.

If any resolved address violates the public-address policy, validation fails.

This is important because checking only the first address could leave a security gap if a hostname resolves to multiple addresses.

## 11.4 IPv4 Ranges Blocked

The validator rejects common private, special-purpose and reserved IPv4 ranges.

| Range | Purpose |
|---|---|
| 0.0.0.0/8 | Current network |
| 10.0.0.0/8 | Private network |
| 100.64.0.0/10 | Shared address space |
| 127.0.0.0/8 | Loopback |
| 169.254.0.0/16 | Link-local |
| 172.16.0.0/12 | Private network |
| 192.0.0.0/24 | Special-purpose |
| 192.0.2.0/24 | Documentation |
| 192.88.99.0/24 | Special-purpose |
| 192.168.0.0/16 | Private network |
| 198.18.0.0/15 | Benchmark testing |
| 198.51.100.0/24 | Documentation |
| 203.0.113.0/24 | Documentation |
| 224.0.0.0/4 | Multicast |
| 240.0.0.0/4 | Reserved |

## 11.5 IPv6 Validation

IPv6 also requires careful validation.

The implementation accepts only global-unicast addresses within:

```text
2000::/3
```

It rejects additional special/documentation/transition ranges, including:

```text
2001::/23
2001:db8::/32
2002::/16
3fff::/20
```

Addresses outside the accepted global-unicast range are rejected.

This also excludes categories such as:

- Loopback.
- Link-local.
- Unique-local.
- IPv4-mapped addresses outside the accepted policy.

## 11.6 Why Validate All DNS Results?

Suppose a hostname returns two addresses:

```text
Public IP
Private IP
```

If the application checks only the first address, the second address may still be used by the HTTP client.

Therefore, the validator checks every returned address.

If any address is unsafe, the destination is rejected.

---

# 12. ValidatedDnsResolver

The class:

```text
security/ValidatedDnsResolver.java
```

integrates URL validation with Apache HttpClient's DNS resolution.

It implements Apache HttpClient's `DnsResolver` interface.

Its purpose is to ensure that DNS resolution performed by the HTTP client uses the same address validation policy.

## 12.1 Why Is This Important?

Imagine this sequence:

1. The application validates a hostname.
2. DNS returns a public IP.
3. The application later performs a new DNS lookup.
4. DNS now returns a private IP.

This kind of change can create a DNS rebinding-related security gap.

A custom DNS resolver reduces this risk by connecting the validation logic to the HTTP client's actual hostname resolution path.

This is stronger than performing only a one-time string validation.

---

# 13. OutboundHttpClientConfig

TraceNest uses a shared Apache HttpClient 5 instance.

The configuration is located in:

```text
config/OutboundHttpClientConfig.java
```

It is used by outbound operations such as monitoring and API testing.

## 13.1 Connection Pooling

The HTTP client uses a pooled connection manager.

Current configuration:

| Property | Value |
|---|---:|
| Maximum total connections | 100 |
| Maximum connections per route | 20 |
| Connection TTL | 60 seconds |
| Idle connection eviction | 30 seconds |

### Why Connection Pooling?

Opening a new connection for every HTTP request creates unnecessary overhead.

Connection pooling allows the application to reuse existing connections when appropriate.

Benefits include:

- Lower connection setup overhead.
- Better resource utilization.
- Improved performance under concurrent monitoring workloads.

## 13.2 Timeouts

The client uses the following timeout values:

| Timeout | Value |
|---|---:|
| Connect timeout | 5 seconds |
| Socket timeout | 20 seconds |
| Connection lease timeout | 5 seconds |
| Response timeout | 20 seconds |

### Why Configure Timeouts?

Without timeouts, outbound requests may remain blocked for too long.

For TraceNest, this is especially important because users can monitor external APIs that may become slow or unresponsive.

Timeouts prevent one slow destination from consuming application resources indefinitely.

## 13.3 Redirects Disabled

Automatic redirects are disabled.

Why?

Consider:

```text
https://public-api.example
       |
       | HTTP 302
       v
http://127.0.0.1:8080/internal
```

If redirects are followed automatically, the original destination may be safe while the redirected destination is unsafe.

Disabling redirects prevents this implicit destination change.

If redirect support is introduced later, every redirect destination must be validated again.

## 13.4 Retries Disabled

Automatic retries are disabled.

Why?

An HTTP request may cause side effects.

For example, a POST request could create a record.

If the client retries automatically, the same operation may be executed multiple times.

Retry behavior should be implemented explicitly where appropriate, with attention to idempotency.

---

# 14. SSRF Protection Limitations

The current implementation provides meaningful application-level protection, but it should not be described as complete production-grade SSRF protection.

Important limitations:

1. DNS answers can change over time.
2. Pooled connections may be reused without a new DNS lookup.
3. A public IP can still host an unwanted or sensitive service.
4. Application validation cannot replace network firewall rules.
5. Redirect handling must remain disabled or validate every redirect.
6. Deployment DNS and proxy behavior can affect actual destinations.

## 14.1 Future Production Hardening

Before public deployment, TraceNest should also use network-level egress restrictions.

For example:

- Prevent the application container from reaching private internal networks.
- Block cloud metadata endpoints at the network layer.
- Restrict outbound destinations where possible.
- Keep DNS and proxy behavior controlled.
- Add SSRF-specific automated security tests.

The strongest approach is defense in depth: application validation plus infrastructure-level restrictions.

---

# 15. Security Testing Checklist

These tests should be repeated after significant authentication or networking changes.

## 15.1 Registration and Login

- [ ] Register a new user.
- [ ] Register the same email again.
- [ ] Confirm duplicate registration returns 409.
- [ ] Login with the correct password.
- [ ] Login with an incorrect password.
- [ ] Confirm invalid credentials return 401.
- [ ] Confirm raw passwords are not stored in PostgreSQL.
- [ ] Confirm password values are not written to application logs.

## 15.2 JWT Testing

- [ ] Call a protected endpoint without a JWT.
- [ ] Confirm 401 Unauthorized.
- [ ] Call with an invalid JWT.
- [ ] Call with an expired JWT.
- [ ] Modify a token payload without a valid signature.
- [ ] Confirm the modified token is rejected.
- [ ] Call with a valid token.
- [ ] Confirm the authenticated request succeeds.
- [ ] Remove an account in a controlled test and verify the account lookup behavior.

## 15.3 Owner-Based Authorization

Create two test accounts.

- [ ] Create a monitor using account A.
- [ ] Try accessing it using account B.
- [ ] Try updating it using account B.
- [ ] Try deleting it using account B.
- [ ] Try accessing its history using account B.
- [ ] Repeat for saved requests, collections and environments.
- [ ] Repeat for webhook management and related data.

Account B must not be able to access account A's private data.

## 15.4 Rate Limiting

- [ ] Send five login requests within 60 seconds.
- [ ] Send another request within the same window.
- [ ] Confirm 429 Too Many Requests.
- [ ] Confirm `Retry-After` is present.
- [ ] Confirm login and registration use separate path-based keys.

## 15.5 SSRF Testing

- [ ] Try localhost.
- [ ] Try private IPv4 addresses.
- [ ] Try IPv4 link-local addresses.
- [ ] Try IPv6 loopback.
- [ ] Try IPv6 unique-local addresses.
- [ ] Try IPv6 link-local addresses.
- [ ] Try documentation IP ranges.
- [ ] Try a hostname resolving to multiple IP addresses.
- [ ] Confirm redirects are not followed automatically.
- [ ] Confirm normal public API endpoints still work.

Previously verified representative blocked addresses include:

```text
192.0.2.1
198.51.100.1
203.0.113.1
198.18.0.1
::1
fc00::1
fe80::1
2001:db8::1
2002::1
```

These are test examples, not an exhaustive proof of SSRF safety.

---

# 16. Security Decisions and Alternatives

| Decision | Why TraceNest Uses It | Alternative |
|---|---|---|
| BCrypt | Adaptive password hashing | Argon2id |
| JWT | Stateless REST authentication | Server-side sessions |
| 24-hour expiry | Balances usability and token lifetime | Short-lived access token plus refresh token |
| Database account lookup | Confirms account existence and current role | Cache with careful invalidation |
| Owner-scoped queries | Prevents cross-user resource access | No acceptable replacement based only on UUIDs |
| ConcurrentHashMap rate limiter | Simple, no additional infrastructure | Redis or API gateway |
| URL and DNS validation | Prevents common SSRF destinations | Network-level egress controls as an additional layer |
| Redirects disabled | Avoids unvalidated destination changes | Explicit redirect handling with revalidation |
| Retries disabled | Avoids accidental repeated operations | Explicit retry logic with idempotency controls |

---

# 17. Known Limitations and Future Improvements

The following should be considered before public production deployment.

## 17.1 JWT Revocation

Stateless JWTs generally remain valid until expiration unless an additional revocation mechanism is implemented.

Possible future approaches:

- Token denylist.
- User token-version field.
- Short-lived access tokens.
- Refresh-token rotation.

## 17.2 Distributed Rate Limiting

The current rate limiter uses an in-memory map.

For multiple backend instances, use a shared rate-limiting mechanism.

## 17.3 Proxy Trust

If TraceNest is deployed behind Nginx or another reverse proxy, remote IP handling must be configured carefully.

Never blindly trust arbitrary forwarded IP headers.

## 17.4 Webhook Signature Verification

Public webhook routes should support appropriate provider-specific signature verification or endpoint secrets.

## 17.5 HTTPS

Production communication must use HTTPS.

JWTs and other credentials must not be transmitted over untrusted plaintext networks.

## 17.6 Secret Management

JWT signing secrets and database credentials should be externalized.

They should never be committed to source control.

## 17.7 Security Logging

Authentication failures, rejected requests and rate-limit events should be logged carefully.

Never log:

- Passwords.
- JWTs.
- Authorization headers.
- Sensitive request payloads.

## 17.8 Dependency Updates

Spring Security, JWT libraries, Apache HttpClient and their transitive dependencies should be kept patched.

---

# 18. Interview-Ready Questions and Answers

## Q1. Explain the authentication architecture of TraceNest.

**Answer:**

TraceNest uses Spring Security with stateless JWT authentication. Users register and log in through the authentication controller. During registration, passwords are hashed using BCrypt. During login, the submitted password is verified against the stored hash. After successful authentication, JwtService generates a signed JWT. For subsequent requests, JwtAuthenticationFilter validates the bearer token, resolves the account and establishes authentication in Spring Security's SecurityContext.

## Q2. Why did you use BCrypt instead of SHA-256?

**Answer:**

SHA-256 is a fast general-purpose hashing algorithm. Password storage requires a deliberately expensive hashing algorithm because attackers may attempt offline password guessing if the database is compromised. BCrypt supports a configurable work factor and is designed for password storage. TraceNest uses BCrypt with strength 12.

## Q3. What is the difference between JWT authentication and session authentication?

**Answer:**

In session authentication, the server maintains session state and the client generally sends a session cookie. In JWT authentication, the client sends a signed token with each request. TraceNest uses JWT because it is a REST-oriented backend intended for independent clients such as mobile and web applications.

## Q4. Is JWT encrypted?

**Answer:**

No, a signed JWT is not necessarily encrypted. The signature protects integrity and helps verify authenticity, but the payload is generally readable. Therefore, confidential information such as passwords must not be included in JWT claims.

## Q5. How do you prevent users from accessing other users' data?

**Answer:**

We use owner-based authorization. The authenticated user's identity is obtained from Spring Security's SecurityContext. Repository and service operations scope resource access by both resource ID and owner ID. This prevents IDOR-style vulnerabilities where someone changes a resource UUID to access another user's data.

## Q6. Why are UUIDs not sufficient for authorization?

**Answer:**

UUIDs make identifiers difficult to guess, but they are not security boundaries. An attacker may obtain a UUID through logs, shared data or another vulnerability. Therefore, every protected resource operation must verify ownership on the backend.

## Q7. Why did you implement a custom JWT filter?

**Answer:**

The custom filter extracts bearer tokens from incoming requests, delegates token validation to JwtService, resolves the account and establishes authentication in Spring Security. This keeps token-processing logic separate from controller code and integrates it into Spring Security's filter chain.

## Q8. Why is the backend stateless?

**Answer:**

TraceNest is a REST API using bearer JWT authentication. Each request carries the authentication token, so the backend does not need an HTTP session to maintain login state. This makes the API suitable for independent clients, although token expiration and revocation require careful design.

## Q9. What is rate limiting?

**Answer:**

Rate limiting restricts how many requests a client can make during a defined time window. TraceNest currently limits login and registration requests to five per minute per remote IP and endpoint path. Excess requests receive HTTP 429 and a Retry-After header.

## Q10. What are the limitations of your rate limiter?

**Answer:**

The current implementation uses an in-memory ConcurrentHashMap. It works for a single application instance, but counters are not shared between instances and are cleared on restart. For distributed deployment, I would use a shared store such as Redis or gateway-level rate limiting.

## Q11. What is SSRF?

**Answer:**

SSRF stands for Server-Side Request Forgery. It occurs when an attacker tricks an application into making outbound requests to destinations that should not be accessible. TraceNest accepts URLs for monitoring and API testing, so SSRF protection is particularly important.

## Q12. How does TraceNest protect against SSRF?

**Answer:**

We validate the URL scheme, hostname and port, reject local and internal hostname patterns, resolve DNS and validate every returned IP address. We also use a custom Apache HttpClient DNS resolver so the validation is integrated into actual hostname resolution. Automatic redirects and retries are disabled.

## Q13. Why do you validate DNS results?

**Answer:**

A hostname may resolve to a private IP even if the hostname itself looks public. Therefore, checking only the URL string is insufficient. We resolve the hostname and validate all returned IP addresses to reduce the risk of DNS-based SSRF.

## Q14. Why use Apache HttpClient instead of Java's basic HTTP client?

**Answer:**

TraceNest requires centralized outbound HTTP configuration, connection pooling, timeouts and custom DNS resolution. Apache HttpClient 5 provides the connection-management and DNS customization capabilities needed for this design. We use a shared configured client rather than creating separate clients for every outbound request.

## Q15. Why disable redirects?

**Answer:**

A redirect can change the destination after the original URL has been validated. If automatic redirects are enabled, a public endpoint could redirect the backend to an internal IP. Disabling redirects avoids this implicit destination change.

## Q16. Is the current SSRF protection completely secure?

**Answer:**

No application-level validator can guarantee complete SSRF protection on its own. DNS changes, connection pooling and network-level behavior must also be considered. I would reinforce the application validation with firewall and container-level egress restrictions before public production deployment.

## Q17. Why are webhook receiver endpoints public?

**Answer:**

External systems need to deliver webhook events to TraceNest without authenticating as a TraceNest user. Therefore, the receiver routes are public by design, while webhook management APIs remain protected. Public delivery still needs suitable endpoint secrets or provider signature verification.

---

# 19. Source Files to Review

Read the actual implementation in this order:

1. `controller/AuthController.java`
2. `dto/UserRegistrationRequest.java`
3. `dto/UserLoginRequest.java`
4. `dto/AuthResponse.java`
5. `service/AuthService.java`
6. `service/UserAccountService.java`
7. `service/JwtService.java`
8. `entity/UserAccount.java`
9. `repository/UserAccountRepository.java`
10. `config/SecurityConfig.java`
11. `security/JwtAuthenticationFilter.java`
12. `security/RateLimitFilter.java`
13. `security/UrlSafetyValidator.java`
14. `security/ValidatedDnsResolver.java`
15. `config/OutboundHttpClientConfig.java`
16. `service/MonitoringEngineService.java`
17. `service/ApiTestingService.java`

Also review:

- `src/main/resources/application.properties`
- `pom.xml`

These contain the external JWT configuration and relevant dependency declarations.

---

# 20. Final Mental Model

Remember TraceNest security through three questions:

## 1. Who is calling?

**BCrypt + JWT + JwtAuthenticationFilter**

## 2. What can they access?

**Spring Security + owner-scoped authorization**

## 3. Where can the server connect?

**URL validation + DNS/IP validation + Apache HttpClient**

All three are necessary.

Authentication without authorization can expose another user's data.

Authorization without outbound URL protection can leave the server vulnerable to SSRF.

Outbound URL protection without authentication can leave the API open to unauthorized callers.

---

**End of Document 04 — Authentication, JWT and Security**
