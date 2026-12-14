package com.tracenest.backend.dto;

import java.time.LocalDate;

public record DailyIncidentStatsResponse(
        LocalDate day,
        Long totalIncidents,
        Long resolvedIncidents,
        Double averageResolutionMinutes
) {
}