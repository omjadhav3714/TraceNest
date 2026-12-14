
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record IncidentResponse(
        UUID id,
        UUID monitorId,
        String monitorName,
        String status,
        String severity,
        String errorMessage,
        LocalDateTime startedAt,
        LocalDateTime acknowledgedAt,
        LocalDateTime resolvedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
