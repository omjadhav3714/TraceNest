package com.tracenest.backend.dto;

public record ConsolidatedAnalyticsResponse(
        String range,

        // Monitoring
        long totalMonitors,
        long upMonitors,
        long downMonitors,
        long unknownMonitors,
        long totalChecks,
        long successfulChecks,
        long failedChecks,
        double uptimePercentage,
        Double averageResponseTimeMs,

        // Incidents
        long incidentsOpened,
        long incidentsResolved,
        long activeIncidents,

        // Webhooks
        long webhookEvents
) {
}