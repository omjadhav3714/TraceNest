
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.DailyMonitoringStatsResponse;
import com.tracenest.backend.service.MonitoringAnalyticsService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/analytics/monitoring")
public class MonitoringAnalyticsController {

    private final MonitoringAnalyticsService analyticsService;

    public MonitoringAnalyticsController(
            MonitoringAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/daily")
    public List<DailyMonitoringStatsResponse> getDailyTrends(
            @RequestParam(defaultValue = "7d") String range) {

        return analyticsService.getDailyTrends(range);
    }
}
