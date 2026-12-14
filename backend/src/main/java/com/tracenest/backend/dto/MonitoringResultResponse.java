
package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record MonitoringResultResponse(
        UUID id,
        UUID monitorId,
        String status,
        Integer httpStatusCode,
        Long responseTimeMs,
        String errorMessage,
        LocalDateTime checkedAt
) {
}
