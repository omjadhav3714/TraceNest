
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.DailyWebhookStatsResponse;
import com.tracenest.backend.service.WebhookTrendAnalyticsService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/analytics/webhooks")
public class WebhookTrendAnalyticsController {

    private final WebhookTrendAnalyticsService analyticsService;

    public WebhookTrendAnalyticsController(
            WebhookTrendAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/daily")
    public List<DailyWebhookStatsResponse> getDailyTrends(
            @RequestParam(defaultValue = "7d") String range) {

        return analyticsService.getDailyTrends(range);
    }
}
