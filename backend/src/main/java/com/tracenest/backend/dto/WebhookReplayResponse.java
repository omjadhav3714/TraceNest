
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record WebhookReplayResponse(
        UUID replayId,
        UUID eventId,
        String destinationUrl,
        String status,
        Integer responseStatusCode,
        Long responseTimeMs,
        String errorMessage,
        LocalDateTime replayedAt
) {}
