package com.tracenest.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record ApiSavedRequestRequest(

        @NotBlank
        @Size(max = 150)
        String name,

        @NotBlank
        @Size(max = 2048)
        @Pattern(
                regexp = "^(https?://.+|\\{\\{[a-zA-Z][a-zA-Z0-9_.-]{0,99}\\}\\}/.+)$",
                message = "URL must start with http://, https:// or a valid environment variable"
        )
        String url,

        @NotBlank
        @Pattern(
                regexp = "GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS"
        )
        String method,

        Map<String, String> headers,

        @Size(max = 1048576)
        String body

) {}