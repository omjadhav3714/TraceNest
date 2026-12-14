
package com.tracenest.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class WebhookEndpointRequest {

    @NotBlank(message = "Webhook name is required")
    @Size(max = 150, message = "Webhook name cannot exceed 150 characters")
    private String name;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
