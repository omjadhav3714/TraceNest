package com.tracenest.backend.dto;

import java.time.LocalDate;

public record DailyWebhookStatsResponse(
        LocalDate day,
        Long eventCount
) {
}