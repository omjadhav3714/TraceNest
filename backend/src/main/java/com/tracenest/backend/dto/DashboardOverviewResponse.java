
package com.tracenest.backend.dto;

import java.time.LocalDateTime;

public record DashboardOverviewResponse(
        long totalMonitors,
        long upMonitors,
        long downMonitors,
        long unknownMonitors,
        Long totalChecks,
        Long successfulChecks,
        Long failedChecks,
        double uptimePercentage,
        Double averageResponseTimeMs,
        LocalDateTime lastCheckedAt
) {}
