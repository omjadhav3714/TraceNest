package com.tracenest.backend.projection;

import java.time.LocalDateTime;

public interface DailyMonitoringStatsProjection {

    LocalDateTime getDay();

    Long getTotalChecks();

    Long getSuccessfulChecks();

    Long getFailedChecks();

    Double getAverageResponseTimeMs();
}