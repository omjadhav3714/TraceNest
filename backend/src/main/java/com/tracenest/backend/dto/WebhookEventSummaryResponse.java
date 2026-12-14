
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record WebhookEventSummaryResponse(
        UUID eventId,
        String method,
        String contentType,
        String sourceIp,
        LocalDateTime receivedAt
) {}
