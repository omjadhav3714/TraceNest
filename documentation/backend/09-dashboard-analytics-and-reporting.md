
# TraceNest Backend — Document 09
# Dashboard, Analytics and Reporting

**Technology Stack:** Java 17, Spring Boot 4.2.0, Spring Data JPA, PostgreSQL

---

# 1. Purpose and Scope

TraceNest collects operational data from multiple backend modules:

1. API Health Monitoring
2. Incident Management
3. Webhook Inspector
4. API Testing

The dashboard and analytics modules make this data easier to understand.

Instead of requiring users to inspect individual monitors, incidents and webhook endpoints, TraceNest provides consolidated information.

This document covers:

- Dashboard overview.
- Monitor status summaries.
- Monitoring statistics.
- Uptime calculation.
- Average response time.
- Last checked information.
- Consolidated analytics.
- Date-range filtering.
- Daily monitoring trends.
- Incident analytics.
- Webhook analytics.
- CSV report generation.
- Missing-date handling.
- Owner-scoped analytics.
- Design decisions and trade-offs.

The API documentation already explains the HTTP contracts. This document focuses on the internal implementation and data flow.

---

# 2. Why Dashboard and Analytics Are Separate

Although both modules display operational information, they solve different problems.

## 2.1 Dashboard

The dashboard answers:

- How many monitors do I have?
- How many are UP?
- How many are DOWN?
- How many checks have been performed?
- What is the overall uptime?
- What is the average response time?
- When was monitoring last performed?

The dashboard is primarily a current operational summary.

## 2.2 Analytics

Analytics answers:

- How has uptime changed over time?
- How many checks occurred during a selected period?
- How many incidents occurred?
- How long did incidents take to resolve?
- How many webhook events were received?
- How did the system perform over 24 hours, 7 days or 30 days?

Analytics is focused on trends and historical performance.

## 2.3 Reporting

Reporting makes selected analytics available as downloadable CSV data.

The user can export operational information for external analysis.

The distinction is:

```text
Dashboard  -> Current operational summary

Analytics  -> Historical and time-based insights

Reporting  -> Downloadable data for external use
```

---

# 3. High-Level Architecture

TraceNest gathers information from existing module repositories.

```text
                    Client
                      |
                      v
             Dashboard / Analytics
                      |
          +-----------+-----------+
          |           |           |
          v           v           v
       Monitor     Incident    Webhook
       Data        Data        Data
          |           |           |
          v           v           v
       Monitor     Incident    Webhook
       Repository  Repository  Repository
          |           |           |
          +-----------+-----------+
                      |
                      v
                  PostgreSQL
```

The dashboard and analytics modules do not need separate copies of monitoring, incident or webhook data.

They query the existing database through their repositories.

This avoids maintaining duplicate operational records.

---

# 4. Package Structure

The relevant classes include:

```text
com.tracenest.backend
    |
    +-- controller
    |      |
    |      +-- DashboardController
    |      +-- ConsolidatedAnalyticsController
    |      +-- AnalyticsExportController
    |
    +-- service
    |      |
    |      +-- DashboardService
    |      +-- ConsolidatedAnalyticsService
    |      +-- AnalyticsExportService
    |
    +-- repository
    |      |
    |      +-- ApiMonitorRepository
    |      +-- MonitoringResultRepository
    |      +-- IncidentRepository
    |      +-- WebhookEventRepository
    |
    +-- projection
    |      |
    |      +-- MonitoringStatsProjection
    |      +-- DailyMonitoringStatsProjection
    |      +-- DailyIncidentStatsProjection
    |      +-- WebhookHourlyStatsProjection
    |
    +-- dto
    |      |
    |      +-- DashboardOverviewResponse
    |      +-- ConsolidatedAnalyticsResponse
    |
    +-- util
           |
           +-- AnalyticsDateUtils
```

The exact DTO and projection names should be kept aligned with the existing source files when making future changes.

Each layer has a distinct responsibility:

| Layer | Responsibility |
|---|---|
| Controller | Exposes dashboard and analytics APIs |
| Service | Applies business rules and combines statistics |
| Repository | Retrieves aggregated data from PostgreSQL |
| Projection | Represents selected aggregate query results |
| DTO | Defines the API response |
| Utility | Handles date-range and calendar-date calculations |

---

# 5. Dashboard Module

The main business logic is implemented in:

```text
service/DashboardService.java
```

The service uses:

```text
ApiMonitorRepository
MonitoringResultRepository
```

The response is represented by:

```text
dto/DashboardOverviewResponse.java
```

The dashboard combines monitor information with monitoring statistics.

## 5.1 Why Use a Dedicated Dashboard Service?

The dashboard needs information from more than one database query.

For example:

- Monitor counts come from API monitor records.
- Check statistics come from monitoring result records.
- Uptime requires a calculation.
- Average response time requires an aggregate.

Putting all these operations in a controller would make the controller responsible for business logic.

A dedicated service keeps the controller thin and centralizes dashboard calculations.

---

# 6. Dashboard Data Flow

The general flow is:

```text
Client
  |
  v
DashboardController
  |
  v
DashboardService
  |
  +--------------------------+
  |                          |
  v                          v
ApiMonitorRepository    MonitoringResultRepository
  |                          |
  v                          v
Monitor Counts          Monitoring Aggregates
  |                          |
  +-------------+------------+
                |
                v
       Dashboard Calculations
                |
                v
     DashboardOverviewResponse
                |
                v
              Client
```

The service obtains the authenticated user's identity through Spring Security.

It then uses that identity when querying monitor and monitoring-result data.

---

# 7. Monitor Status Summary

The dashboard provides counts for monitor statuses.

The summary includes:

- Total monitors.
- UP monitors.
- DOWN monitors.
- UNKNOWN monitors.

Conceptually:

```text
Total Monitors = UP + DOWN + UNKNOWN
```

The status summary gives the user a quick view of the current monitoring state.

Example:

```text
Total Monitors: 10

UP:       7
DOWN:     2
UNKNOWN:  1
```

The UNKNOWN category is useful for monitors that do not yet have a definitive health status.

It should not be interpreted as UP.

## 7.1 Why Count Monitors Separately From Monitoring Results?

A monitor represents a configured endpoint.

A monitoring result represents one execution of a health check.

One monitor can have hundreds or thousands of monitoring results.

Therefore, counting monitors and counting monitoring checks are different operations.

---

# 8. Monitoring Statistics Projection

The dashboard uses:

```text
projection/MonitoringStatsProjection.java
```

A projection allows the repository to return selected aggregate values rather than loading complete entity objects.

This is useful for dashboard calculations.

For example, the service needs statistics such as:

- Total checks.
- Successful checks.
- Average response time.
- Last checked timestamp.

It does not need every monitoring result entity to calculate these values.

## 8.1 Why Use a Projection?

Imagine a monitor has 100,000 historical monitoring results.

Loading all 100,000 entity objects just to calculate an average would be wasteful.

A database aggregate query can calculate the required values directly.

The database performs the aggregation and returns a small result.

Benefits:

- Less data transferred from PostgreSQL.
- Fewer entity objects created.
- Reduced application memory usage.
- Clear separation between aggregate results and full entities.

---

# 9. Uptime Calculation

Uptime is calculated using successful monitoring checks divided by total monitoring checks.

The formula is:

```text
Uptime Percentage =
    (Successful Checks / Total Checks) * 100
```

For example:

```text
Total Checks      = 100
Successful Checks = 98

Uptime = (98 / 100) * 100

Uptime = 98.00%
```

The dashboard calculation rounds the result to two decimal places.

## 9.1 Why Calculate Uptime From Monitoring Results?

A monitor's current status tells us whether it is currently UP or DOWN.

It does not tell us how reliably it performed over time.

For example:

```text
Current Status = UP

Previous Checks:
UP
UP
DOWN
UP
DOWN
UP
```

The endpoint is currently healthy, but its historical uptime is lower than 100%.

Uptime must therefore be calculated from monitoring history rather than only from the current monitor status.

## 9.2 Empty Monitoring History

If there are no monitoring results, the application must avoid division by zero.

The implementation should be understood with this edge case in mind: uptime cannot be calculated from a zero-check denominator.

The dashboard represents monitors without sufficient check history separately from monitors with measured successful or failed checks.

---

# 10. Average Response Time

The dashboard also provides average response time.

Conceptually:

```text
Average Response Time =
    Sum of Measured Response Times / Number of Measurements
```

Example:

```text
Response Times:

100 ms
200 ms
300 ms

Average = (100 + 200 + 300) / 3

Average = 200 ms
```

The average response time gives users an indication of endpoint performance.

## 10.1 Why Is Average Response Time Useful?

An API can return HTTP 200 while still being slow.

For example:

```text
API A -> UP, 100 ms
API B -> UP, 2500 ms
```

Both endpoints are technically healthy, but their performance differs significantly.

Monitoring availability and monitoring performance are related but different concerns.

## 10.2 Limitation of Average

Average response time can hide extreme values.

For example:

```text
100 ms
110 ms
120 ms
5000 ms
```

The average is affected by the unusually slow request.

A future analytics improvement could include:

- P50 latency.
- P90 latency.
- P95 latency.
- P99 latency.
- Maximum response time.

These metrics provide a better understanding of latency distribution.

They should be considered future enhancements unless separately implemented.

---

# 11. Last Checked Information

The dashboard includes the most recent monitoring timestamp.

This helps users understand how fresh the displayed monitoring state is.

For example:

```text
Last Checked:
2026-12-08 11:30:00
```

A monitor may display UP based on its previous check, but that result can become stale if the next check has not yet occurred.

The timestamp provides important context for interpreting the status.

---

# 12. Consolidated Analytics Module

The consolidated analytics module combines data from multiple TraceNest features.

The main classes are:

```text
controller/ConsolidatedAnalyticsController.java

service/ConsolidatedAnalyticsService.java
```

The API is:

```http
GET /api/analytics/overview?range=24h
```

Supported ranges:

```text
24h
7d
30d
```

The controller delegates to:

```java
ConsolidatedAnalyticsService.getOverview(range)
```

The service validates the requested range and prepares the analytics response.

An invalid range returns HTTP 400.

## 12.1 Why Consolidated Analytics?

Without consolidated analytics, the frontend would need to call several separate APIs and combine the results itself.

For example:

```text
Monitoring Statistics API
Incident Statistics API
Webhook Statistics API
```

The frontend would then need to coordinate these responses.

Consolidated analytics moves that responsibility to the backend.

The backend already understands the database relationships and can calculate the combined result.

This provides a single response for the analytics dashboard.

---

# 13. Supported Analytics Ranges

TraceNest supports three rolling time ranges.

| Range | Meaning |
|---|---|
| 24h | Previous 24 hours |
| 7d | Previous 7 days |
| 30d | Previous 30 days |

The service calculates the time window using the current local date and time.

Conceptually:

```text
end = LocalDateTime.now()

24h:
start = end - 24 hours

7d:
start = end - 7 days

30d:
start = end - 30 days
```

These are rolling ranges rather than fixed calendar periods.

For example, a 24-hour report requested at 3 PM covers the previous 24 hours from that point, not simply the current calendar day.

## 13.1 Why Support Multiple Ranges?

Different time windows help answer different questions.

- 24h: Recent operational activity.
- 7d: Short-term trends.
- 30d: Longer-term reliability patterns.

The same analytics logic can be reused with different time boundaries.

---

# 14. Consolidated Analytics Data

The consolidated response combines information from:

1. API monitors.
2. Monitoring results.
3. Incidents.
4. Webhook events.

The response includes summary information such as:

- Selected range.
- Monitor totals.
- Monitoring check totals.
- Uptime.
- Response time.
- Incident statistics.
- Webhook event statistics.

The important design decision is that these values are calculated from their respective source tables.

For example:

```text
Monitor Information
       |
       v
api_monitors

Monitoring Information
       |
       v
monitoring_results

Incident Information
       |
       v
incidents

Webhook Information
       |
       v
webhook_events
```

This avoids mixing unrelated records into a single persistence model.

---

# 15. Analytics Repository Queries and Projections

Analytics uses aggregate queries rather than retrieving complete histories.

The relevant projection types include:

```text
DailyMonitoringStatsProjection
DailyIncidentStatsProjection
WebhookHourlyStatsProjection
```

Each projection represents a particular aggregate result.

## 15.1 DailyMonitoringStatsProjection

Used for daily monitoring statistics.

It provides the data needed to build daily monitoring trends.

Examples include:

- Check counts.
- Successful checks.
- Failed checks.
- Response-time statistics.

The service can use these values to calculate daily uptime and other monitoring metrics.

## 15.2 DailyIncidentStatsProjection

Used for daily incident statistics.

It provides incident-related aggregate information for the selected period.

This supports:

- Incident counts.
- Resolution-related reporting.
- Daily incident trends.

## 15.3 WebhookHourlyStatsProjection

Used for hourly webhook aggregation.

The underlying PostgreSQL query uses:

```sql
date_trunc('hour', received_at)
```

This groups webhook events into hourly buckets.

For example:

```text
10:00 -> 15 events
11:00 -> 22 events
12:00 ->  8 events
```

The projection allows the application to consume aggregate results without loading every webhook event.

## 15.4 Why Use PostgreSQL Aggregation?

PostgreSQL is designed to perform filtering and aggregation efficiently.

Instead of transferring every row to Java and grouping it manually, the database can perform operations such as:

- COUNT
- AVG
- SUM
- GROUP BY
- Date filtering
- Date truncation

The application receives the smaller aggregate result.

This reduces unnecessary database-to-application data transfer.

---

# 16. Owner-Scoped Analytics

Analytics must follow the same user ownership rules as the rest of TraceNest.

The authenticated user's UUID is obtained from the security context.

The analytics service passes that identity to repository queries.

Conceptually:

```text
Incoming Request
       |
       v
JWT Authentication
       |
       v
Authenticated User UUID
       |
       v
Analytics Service
       |
       v
Owner-Scoped Repository Queries
       |
       v
User's Monitoring / Incident / Webhook Data
```

This is important because aggregate queries can expose sensitive information just as ordinary entity queries can.

For example, a global webhook count would be incorrect for a user's private dashboard.

The aggregation must be restricted to that user's records.

## 16.1 Why Not Accept ownerId From the Client?

The client must not decide which user's data is returned.

If the client could submit an arbitrary owner UUID, it could attempt to retrieve another user's statistics.

Using the authenticated identity avoids this trust problem.

---

# 17. Analytics Date Utility

The date utility is:

```text
util/AnalyticsDateUtils.java
```

The important method is:

```java
getDates(start, end)
```

It generates the calendar dates between the supplied start and end dates inclusively.

This is important because database aggregation queries generally return only dates or hours for which records exist.

For example, suppose monitoring activity exists on:

```text
Monday
Tuesday
Friday
```

A raw aggregate query may return only those three dates.

However, a chart should normally show the missing days as well.

The date utility generates the complete calendar sequence.

Example:

```text
Monday
Tuesday
Wednesday
Thursday
Friday
```

The service can then combine the generated dates with the actual aggregate results.

---

# 18. Handling Missing Calendar Dates

This was an important reporting improvement in TraceNest.

Initially, an analytics query may return only dates that contain activity.

That creates a problem for charts and CSV reports.

Consider:

| Date | Checks |
|---|---:|
| Monday | 100 |
| Tuesday | 120 |
| Wednesday | No records |
| Thursday | No records |
| Friday | 80 |

If the backend returns only dates with records, the report becomes incomplete from a calendar perspective.

The frontend may also display a misleading continuous trend.

TraceNest handles this by generating every calendar date in the selected range and filling missing activity with zero values.

The result becomes:

| Date | Checks |
|---|---:|
| Monday | 100 |
| Tuesday | 120 |
| Wednesday | 0 |
| Thursday | 0 |
| Friday | 80 |

## 18.1 Why Fill Missing Counts With Zero?

No records for a day means there were no recorded events for that metric during that day.

For count-based metrics, zero is appropriate.

Examples:

- Monitoring checks: 0.
- Incidents: 0.
- Webhook events: 0.

## 18.2 Why Keep Empty Averages Blank?

An average is meaningful only when measurements exist.

Suppose a day has zero monitoring checks.

Calculating average response time for that day would require dividing by zero.

Therefore:

- Count values become zero.
- Uptime is represented as `0.00` in the daily export when there are no checks.
- Average response time remains blank.
- Average incident resolution duration remains blank when no applicable resolved incidents exist.

This is an important distinction between zero activity and a mathematically undefined average.

---

# 19. Analytics CSV Export

TraceNest provides downloadable analytics reports.

The relevant classes are:

```text
controller/AnalyticsExportController.java

service/AnalyticsExportService.java
```

The endpoint is:

```http
GET /api/analytics/export?range=24h
```

Supported ranges:

```text
24h
7d
30d
```

The controller returns a CSV attachment.

The response uses:

```text
Content-Type: text/csv
```

The generated filename follows this pattern:

```text
tracenest-analytics-{range}.csv
```

Examples:

```text
tracenest-analytics-24h.csv
tracenest-analytics-7d.csv
tracenest-analytics-30d.csv
```

## 19.1 Why CSV?

CSV is a simple and widely supported format.

Users can open CSV files using:

- Microsoft Excel.
- Google Sheets.
- LibreOffice Calc.
- Python pandas.
- Other data-analysis tools.

CSV is also easy to generate without introducing a separate spreadsheet-generation library.

For the current reporting requirements, CSV is sufficient.

---

# 20. CSV Export Data Sources

The export service combines data from the existing repositories.

The important data sources include:

```text
MonitoringResultRepository
IncidentRepository
WebhookEventRepository
```

The service uses projections such as:

```text
DailyMonitoringStatsProjection
DailyIncidentStatsProjection
WebhookHourlyStatsProjection
```

The CSV contains operational metrics such as:

- Daily monitoring checks.
- Daily uptime.
- Response-time information.
- Incident counts.
- Incident resolution duration.
- Webhook event counts.

This creates a consolidated operational report.

## 20.1 Why Reuse Existing Repositories?

The reporting module should not create duplicate persistence models.

Monitoring information already exists in the monitoring tables.

Incident information already exists in the incident table.

Webhook information already exists in the webhook event table.

The export service queries these existing records and combines their aggregate results.

This avoids unnecessary duplication.

---

# 21. CSV Generation Flow

The export flow is:

```text
Client
  |
  v
AnalyticsExportController
  |
  v
AnalyticsExportService
  |
  v
Validate Range
  |
  v
Determine Start and End
  |
  +-------------------------------+
  |               |               |
  v               v               v
Monitoring      Incidents       Webhooks
Repository      Repository      Repository
  |               |               |
  +---------------+---------------+
                  |
                  v
          Aggregate Statistics
                  |
                  v
          Generate Calendar Dates
                  |
                  v
          Fill Missing Date Values
                  |
                  v
             Build CSV
                  |
                  v
          Return CSV Attachment
```

The export service is responsible for coordinating the data sources and constructing the final report.

The controller is responsible for returning the file with the appropriate HTTP response headers.

---

# 22. Why Fill Missing Dates in the Backend?

It would be possible to return sparse data and let the frontend fill missing dates.

However, CSV exports may be consumed outside the frontend.

For example, a user may download a report and open it directly in Excel.

Therefore, the backend should provide a complete calendar sequence.

This ensures consistent reporting regardless of which client consumes the data.

The date utility also keeps this logic reusable.

---

# 23. Date and Time Considerations

The current analytics implementation uses:

```java
LocalDateTime
LocalDate
```

The rolling ranges are calculated using the application's local date and time.

The monitoring query uses a date-time boundary:

```text
checkedAt >= start
checkedAt <= end
```

This includes records within the selected range boundaries.

The current implementation should not be described as performing complete UTC normalization.

## 23.1 Why Does Timezone Matter?

Suppose the backend runs in a different timezone from the user.

A daily report may group records differently depending on the timezone used by the application and database.

This becomes more important when users operate across multiple regions.

## 23.2 Possible Future Improvement

A more advanced implementation could:

- Store timestamps consistently in UTC.
- Define an explicit reporting timezone.
- Convert timestamps at the API boundary.
- Use timezone-aware database types where appropriate.
- Test daylight-saving transitions if supporting affected regions.

These are future hardening considerations, not assumptions about the current implementation.

---

# 24. Why Not Retrieve Every Entity for Analytics?

Suppose a user has:

```text
100 monitors
100,000 monitoring results
5,000 incidents
50,000 webhook events
```

Loading all these entities into Java to calculate a few summary values would be inefficient.

The current architecture uses database aggregation and projections.

The database performs the expensive filtering and grouping operations.

The application then combines the smaller results.

This is generally more scalable than loading every historical record into memory.

---

# 25. Why Not Create a Separate Analytics Database?

A separate analytics database can be useful for very large systems.

However, TraceNest currently uses a modular monolith with PostgreSQL.

The existing database is sufficient for the current workload and portfolio project.

A separate analytics platform would introduce additional infrastructure and synchronization requirements.

For the current product:

- PostgreSQL stores operational data.
- Repository queries calculate aggregate values.
- Analytics services combine those values.
- CSV export provides external reporting.

This keeps the architecture simple and cost-conscious.

A separate analytics database or event pipeline can be considered if query volume and data size justify it.

---

# 26. Important Design Decisions and Trade-offs

## 26.1 Dashboard and Analytics Are Separate

Dashboard focuses on current operational state.

Analytics focuses on historical trends.

Keeping them separate avoids mixing two different user requirements.

## 26.2 Use Projections for Aggregates

Projections return only the fields needed by aggregate calculations.

This avoids loading complete entity graphs.

## 26.3 Aggregate in PostgreSQL

PostgreSQL performs filtering, grouping and aggregate calculations.

The application combines the results rather than processing all raw records.

## 26.4 Use Owner-Scoped Queries

Every user's analytics must be restricted to their own data.

The owner identity comes from Spring Security, not client input.

## 26.5 Use Rolling Date Ranges

The 24h, 7d and 30d ranges are calculated relative to the current time.

This makes the report useful at any point during the day.

## 26.6 Fill Missing Calendar Dates

The backend generates complete date sequences so that charts and exports do not silently omit inactive dates.

## 26.7 Use CSV for Initial Reporting

CSV provides a simple, interoperable format without introducing unnecessary dependencies.

---

# 27. Known Limitations and Future Improvements

The following are potential improvements rather than features that should be assumed to exist.

## 27.1 Percentile Latency Metrics

Average response time does not show the full latency distribution.

Future analytics could include:

- P50.
- P90.
- P95.
- P99.
- Maximum latency.

These would make performance analysis more useful.

## 27.2 Timezone-Aware Reporting

The current implementation uses LocalDateTime-based date calculations.

A future version could introduce explicit timezone handling and UTC storage conventions.

## 27.3 Pagination for Detailed Analytics

The current analytics endpoints focus on aggregated data.

Detailed event-level reports could eventually support pagination and filtering.

## 27.4 Caching

Frequently requested dashboard summaries could be cached if query volume becomes significant.

However, caching introduces invalidation concerns when monitoring results or incidents change.

It is not necessary to introduce caching prematurely.

## 27.5 Historical Data Retention

Monitoring results and webhook events can grow continuously.

A retention policy or archival strategy could be introduced to control database growth.

## 27.6 Asynchronous CSV Generation

The current export flow generates and returns the CSV through the request.

For very large reports, asynchronous export generation could be more appropriate.

The application could generate a report in the background and let the user retrieve it when complete.

## 27.7 Additional Analytics

Future reports could include:

- Monitor-specific uptime history.
- Incident frequency by severity.
- Mean time to acknowledge.
- Mean time to recovery.
- Slowest endpoints.
- Webhook delivery and replay trends.
- API response-code distribution.

---

# 28. Testing Checklist

## 28.1 Dashboard

- [ ] Retrieve dashboard overview using a valid JWT.
- [ ] Confirm total monitor count.
- [ ] Confirm UP monitor count.
- [ ] Confirm DOWN monitor count.
- [ ] Confirm UNKNOWN monitor count.
- [ ] Confirm total checks.
- [ ] Confirm successful checks.
- [ ] Confirm uptime calculation.
- [ ] Confirm average response time.
- [ ] Confirm last checked timestamp.
- [ ] Test a user with no monitors.
- [ ] Test a monitor without monitoring history.

## 28.2 Consolidated Analytics

- [ ] Request `range=24h`.
- [ ] Request `range=7d`.
- [ ] Request `range=30d`.
- [ ] Confirm invalid ranges return HTTP 400.
- [ ] Confirm monitoring data is restricted to the authenticated owner.
- [ ] Confirm incident data is restricted to the authenticated owner.
- [ ] Confirm webhook data is restricted to the authenticated owner.
- [ ] Confirm totals match the underlying database records.

## 28.3 Date Filtering

- [ ] Create monitoring results inside the requested range.
- [ ] Create monitoring results outside the requested range.
- [ ] Confirm only in-range results are included.
- [ ] Test records at the start boundary.
- [ ] Test records at the end boundary.
- [ ] Confirm the rolling range is calculated from the current time.

## 28.4 Daily Trends

- [ ] Create activity on multiple dates.
- [ ] Leave one or more dates without activity.
- [ ] Confirm all calendar dates are returned in the report.
- [ ] Confirm missing count values become zero.
- [ ] Confirm average response time remains blank when there are no measurements.
- [ ] Confirm the daily trend is ordered chronologically.

## 28.5 CSV Export

- [ ] Export 24h report.
- [ ] Export 7d report.
- [ ] Export 30d report.
- [ ] Confirm `Content-Type` is `text/csv`.
- [ ] Confirm the filename contains the selected range.
- [ ] Open the CSV in Excel or Google Sheets.
- [ ] Confirm headers are correct.
- [ ] Confirm daily monitoring statistics.
- [ ] Confirm uptime values.
- [ ] Confirm incident statistics.
- [ ] Confirm resolution-duration values.
- [ ] Confirm webhook event statistics.
- [ ] Confirm inactive calendar dates are included.
- [ ] Confirm empty averages are blank rather than misleading zero values.
- [ ] Confirm one user's export does not include another user's data.

---

# 29. Interview-Ready Questions and Answers

## Q1. What is the difference between a dashboard and analytics?

**Answer:**

The dashboard provides a current operational summary, such as monitor status, total checks, uptime and average response time. Analytics focuses on historical trends over selected periods, including monitoring performance, incidents and webhook activity.

## Q2. How do you calculate uptime?

**Answer:**

Uptime is calculated as successful monitoring checks divided by total monitoring checks, multiplied by 100. The result is rounded to two decimal places. The calculation is based on monitoring history rather than only the current monitor status.

## Q3. Why use projections instead of loading entities?

**Answer:**

Dashboard and analytics queries usually need aggregate values rather than complete database records. Projections allow the database to return only the required fields. This reduces unnecessary entity loading, memory usage and data transfer.

## Q4. Why perform aggregation in PostgreSQL?

**Answer:**

PostgreSQL supports aggregate functions and grouping operations. It is more efficient to filter and aggregate data in the database than to load thousands of records into Java and calculate everything in application memory.

## Q5. How does consolidated analytics work?

**Answer:**

The consolidated analytics service obtains the authenticated user's UUID and queries monitoring, incident and webhook repositories. It combines their aggregate results into one response for the selected range. This avoids making the frontend coordinate several separate analytics APIs.

## Q6. How do you support different analytics ranges?

**Answer:**

The service accepts 24h, 7d or 30d. It calculates the end time using the current local date and time and calculates the start time by subtracting the requested duration. Repository queries then filter records using those boundaries.

## Q7. How do you handle missing dates in analytics?

**Answer:**

Database aggregation queries return only dates with activity. TraceNest uses AnalyticsDateUtils to generate every calendar date between the selected boundaries. The service then merges the actual statistics into that sequence and fills missing count values with zero. This gives the frontend and CSV export a complete timeline.

## Q8. Why not fill missing average response time with zero?

**Answer:**

An average is undefined when there are no measurements. Returning zero would imply that the API responded instantly. Therefore, count metrics use zero for inactive dates, while averages remain blank when no measurements exist.

## Q9. Why did you choose CSV for reporting?

**Answer:**

CSV is widely supported by spreadsheet and data-analysis tools. It is easy to generate and does not require a heavyweight spreadsheet dependency. It meets the initial reporting requirements while keeping the backend simple.

## Q10. How do you protect analytics data between users?

**Answer:**

The authenticated user's UUID is obtained from Spring Security. The analytics service passes that UUID to owner-scoped repository queries. The client cannot request another user's statistics by submitting an arbitrary owner ID.

## Q11. What is the purpose of date_trunc in PostgreSQL?

**Answer:**

`date_trunc` groups timestamp values into a specified time unit. TraceNest uses `date_trunc('hour', received_at)` for hourly webhook aggregation. This allows the service to count webhook events by hour without retrieving every individual event.

## Q12. Why not create a separate analytics database?

**Answer:**

The current workload does not justify the added infrastructure and synchronization complexity. PostgreSQL already stores the operational records and can efficiently calculate the required aggregates. A separate analytics platform can be introduced if data volume or query requirements grow significantly.

## Q13. What are the limitations of average response time?

**Answer:**

Average response time can hide outliers and slow requests. For example, a small number of very slow requests can affect the average, while the average still does not explain the distribution. Percentile metrics such as P95 and P99 would provide a better picture of latency.

## Q14. What would you improve in the analytics module?

**Answer:**

I would add percentile latency metrics, explicit timezone handling, more detailed incident analytics, retention policies and asynchronous report generation for large exports. I would also consider caching frequently requested aggregates if query volume justified it.

---

# 30. Source Files to Review

Read these files in order.

## Dashboard

1. `controller/DashboardController.java`
2. `service/DashboardService.java`
3. `dto/DashboardOverviewResponse.java`
4. `repository/ApiMonitorRepository.java`
5. `repository/MonitoringResultRepository.java`
6. `projection/MonitoringStatsProjection.java`

## Consolidated Analytics

7. `controller/ConsolidatedAnalyticsController.java`
8. `service/ConsolidatedAnalyticsService.java`
9. `projection/DailyMonitoringStatsProjection.java`
10. `projection/DailyIncidentStatsProjection.java`
11. `projection/WebhookHourlyStatsProjection.java`
12. `repository/IncidentRepository.java`
13. `repository/WebhookEventRepository.java`

## CSV Reporting

14. `controller/AnalyticsExportController.java`
15. `service/AnalyticsExportService.java`
16. `util/AnalyticsDateUtils.java`

## Database

17. `src/main/resources/db/migration/V1__initial_schema.sql`

Review the monitoring, incident and webhook tables and their indexes.

---

# 31. Final Mental Model

Remember this module as three connected capabilities.

```text
             PostgreSQL
                  |
        +---------+---------+
        |         |         |
        v         v         v
     Monitors  Incidents  Webhooks
        |         |         |
        +---------+---------+
                  |
                  v
          Dashboard / Analytics
                  |
          +-------+-------+
          |               |
          v               v
       Dashboard      Consolidated
       Summary        Analytics
                          |
                          v
                    Date Filtering
                          |
                          v
                    Aggregate Queries
                          |
                          v
                    Daily Statistics
                          |
                          v
                    CSV Export
```

The most important architectural distinction is:

**The dashboard summarizes current operational state. Analytics aggregates historical information over a selected time range. Reporting packages that information into a portable CSV file.**

The backend reuses existing repositories and PostgreSQL aggregation instead of duplicating operational data or loading entire histories into application memory.

---

**End of Document 09 — Dashboard, Analytics and Reporting**
