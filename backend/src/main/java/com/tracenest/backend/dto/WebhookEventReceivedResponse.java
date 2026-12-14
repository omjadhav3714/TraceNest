
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record WebhookEventReceivedResponse(
        UUID eventId,
        String message,
        LocalDateTime receivedAt
) {}
