
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

public record WebhookEventDetailResponse(
        UUID eventId,
        UUID endpointId,
        String endpointName,
        String method,
        Map<String, String> headers,
        String payload,
        String contentType,
        String sourceIp,
        LocalDateTime receivedAt
) {}
