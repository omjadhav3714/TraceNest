
package com.tracenest.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record ApiTestRequest(

        @NotBlank(message = "Request URL is required")
        @Size(max = 2048)
        @Pattern(
            regexp = "^https?://.+$",
            message = "URL must start with http:// or https://"
        )
        String url,

        @NotBlank(message = "HTTP method is required")
        @Pattern(
            regexp = "GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS",
            message = "Unsupported HTTP method"
        )
        String method,

        Map<String, String> headers,

        @Size(max = 1048576, message = "Request body cannot exceed 1 MB")
        String body
) {}
