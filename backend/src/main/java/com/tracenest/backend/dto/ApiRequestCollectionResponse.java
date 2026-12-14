package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record ApiRequestCollectionResponse(
        UUID id,
        String name,
        String description,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}