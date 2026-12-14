package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

public record ApiSavedRequestResponse(
        UUID id,
        String name,
        String url,
        String method,
        Map<String, String> headers,
        String body,
        UUID collectionId,
        String collectionName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}