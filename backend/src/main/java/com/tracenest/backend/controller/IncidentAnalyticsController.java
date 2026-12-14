
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.DailyIncidentStatsResponse;
import com.tracenest.backend.service.IncidentAnalyticsService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/analytics/incidents")
public class IncidentAnalyticsController {

    private final IncidentAnalyticsService analyticsService;

    public IncidentAnalyticsController(
            IncidentAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/daily")
    public List<DailyIncidentStatsResponse> getDailyTrends(
            @RequestParam(defaultValue = "7d") String range) {

        return analyticsService.getDailyTrends(range);
    }
}
