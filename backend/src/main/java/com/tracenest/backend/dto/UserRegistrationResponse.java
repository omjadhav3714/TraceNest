package com.tracenest.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record UserRegistrationResponse(
    UUID id,
    String email,
    String role,
    LocalDateTime createdAt
) {}