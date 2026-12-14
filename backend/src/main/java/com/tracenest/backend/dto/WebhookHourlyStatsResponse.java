
package com.tracenest.backend.dto;

import java.time.LocalDateTime;

public record WebhookHourlyStatsResponse(
        LocalDateTime hour,
        Long eventCount
) {}
