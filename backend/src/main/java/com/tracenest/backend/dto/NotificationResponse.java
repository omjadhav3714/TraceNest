
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        UUID incidentId,
        String type,
        String title,
        String message,
        LocalDateTime readAt,
        LocalDateTime createdAt
) {
}
