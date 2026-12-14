
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record WebhookEndpointCreatedResponse(
        UUID id,
        String name,
        String endpointUrl,
        boolean active,
        LocalDateTime createdAt
) {}
