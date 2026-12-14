
package com.tracenest.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record WebhookReplayRequest(

        @NotBlank(message = "Destination URL is required")
        @Size(max = 2048)
        @Pattern(
            regexp = "^https?://.+$",
            message = "Destination must use HTTP or HTTPS"
        )
        String destinationUrl,

        Map<String, String> headers

) {}
