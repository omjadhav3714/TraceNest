package com.tracenest.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record ApiEnvironmentRequest(

        @NotBlank
        @Size(max = 100)
        String name,

        Map<String, String> variables

) {}