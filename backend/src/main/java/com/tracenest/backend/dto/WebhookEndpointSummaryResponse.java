
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record WebhookEndpointSummaryResponse(
        UUID id,
        String name,
        boolean active,
        LocalDateTime createdAt
) {}
