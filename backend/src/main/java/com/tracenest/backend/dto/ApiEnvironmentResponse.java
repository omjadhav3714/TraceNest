package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

public record ApiEnvironmentResponse(
        UUID id,
        String name,
        Map<String, String> variables,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}