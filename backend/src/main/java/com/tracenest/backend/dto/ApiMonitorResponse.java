package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record ApiMonitorResponse(
        UUID id,
        String name,
        String url,
        String method,
        Integer intervalSeconds,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}