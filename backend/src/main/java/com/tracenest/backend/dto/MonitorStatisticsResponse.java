
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record MonitorStatisticsResponse(
        UUID monitorId,
        String monitorName,
        String currentStatus,
        Long totalChecks,
        Long successfulChecks,
        Long failedChecks,
        double uptimePercentage,
        Double averageResponseTimeMs,
        LocalDateTime lastCheckedAt
) {
}
