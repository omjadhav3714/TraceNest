
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.WebhookAnalyticsResponse;
import com.tracenest.backend.service.WebhookAnalyticsService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
public class WebhookAnalyticsController {

    private final WebhookAnalyticsService analyticsService;

    public WebhookAnalyticsController(
            WebhookAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/api/webhook-endpoints/{endpointId}/analytics")
    public WebhookAnalyticsResponse getEndpointAnalytics(
            @PathVariable UUID endpointId) {

        return analyticsService.getEndpointAnalytics(endpointId);
    }

    @GetMapping("/api/webhook-analytics/overview")
    public WebhookAnalyticsResponse getGlobalAnalytics() {

        return analyticsService.getGlobalAnalytics();
    }
}
