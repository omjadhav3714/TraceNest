
package com.tracenest.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;

public class ApiMonitorRequest {

    @NotBlank(message = "Monitor name is required")
    @Size(max = 150, message = "Name cannot exceed 150 characters")
    private String name;

    @NotBlank(message = "URL is required")
    @Size(max = 2048, message = "URL is too long")
    @Pattern(
        regexp = "^https?://.+$",
        message = "URL must start with http:// or https://"
    )
    private String url;

    @NotBlank(message = "HTTP method is required")
    @Pattern(
        regexp = "GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS",
        message = "Unsupported HTTP method"
    )
    private String method = "GET";

    @NotNull(message = "Interval is required")
    @Min(value = 30, message = "Interval must be at least 30 seconds")
    @Max(value = 86400, message = "Interval cannot exceed 24 hours")
    private Integer intervalSeconds = 60;

    public ApiMonitorRequest() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getMethod() {
        return method;
    }

    public void setMethod(String method) {
        this.method = method;
    }

    public Integer getIntervalSeconds() {
        return intervalSeconds;
    }

    public void setIntervalSeconds(Integer intervalSeconds) {
        this.intervalSeconds = intervalSeconds;
    }
}
