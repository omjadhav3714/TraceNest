package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ApiRequestExecutionResponse(
        UUID id,
        UUID savedRequestId,
        UUID environmentId,
        String environmentName,
        String requestMethod,
        String requestUrl,
        String executionStatus,
        Integer statusCode,
        Long responseTimeMs,
        Map<String, List<String>> responseHeaders,
        String responseBody,
        boolean responseBodyTruncated,
        String errorMessage,
        LocalDateTime executedAt
) {}