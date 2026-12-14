package com.tracenest.backend.projection;

import java.time.LocalDateTime;

public interface DailyIncidentStatsProjection {

    LocalDateTime getDay();

    Long getTotalIncidents();

    Long getResolvedIncidents();

    Double getAverageResolutionMinutes();
}