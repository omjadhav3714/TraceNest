
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record WebhookAnalyticsResponse(
        UUID endpointId,
        String endpointName,
        Long totalEvents,
        Long eventsToday,
        Long eventsLast24Hours,
        LocalDateTime lastEventAt,
        List<WebhookHourlyStatsResponse> hourlyStats
) {}
