
package com.tracenest.backend.projection;

import java.time.LocalDateTime;

public interface MonitoringStatsProjection {

    Long getTotalChecks();

    Long getSuccessfulChecks();

    Long getFailedChecks();

    Double getAverageResponseTimeMs();

    LocalDateTime getLastCheckedAt();
}
