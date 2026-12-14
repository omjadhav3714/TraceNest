package com.tracenest.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ApiRequestCollectionRequest(

        @NotBlank
        @Size(max = 150)
        String name,

        @Size(max = 500)
        String description

) {}