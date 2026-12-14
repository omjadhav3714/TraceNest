package com.tracenest.backend.dto;

import java.time.LocalDate;

public record DailyMonitoringStatsResponse(
        LocalDate day,
        Long totalChecks,
        Long successfulChecks,
        Long failedChecks,
        Double averageResponseTimeMs
) {
}