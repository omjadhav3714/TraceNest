
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.ConsolidatedAnalyticsResponse;
import com.tracenest.backend.service.ConsolidatedAnalyticsService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
public class ConsolidatedAnalyticsController {

    private final ConsolidatedAnalyticsService analyticsService;

    public ConsolidatedAnalyticsController(
            ConsolidatedAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/overview")
    public ConsolidatedAnalyticsResponse getOverview(
            @RequestParam(defaultValue = "7d") String range) {

        return analyticsService.getOverview(range);
    }
}
