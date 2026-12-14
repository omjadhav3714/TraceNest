
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.MonitorStatisticsResponse;
import com.tracenest.backend.service.MonitoringStatisticsService;

import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/monitors")
public class MonitoringStatisticsController {

    private final MonitoringStatisticsService statisticsService;

    public MonitoringStatisticsController(
            MonitoringStatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @GetMapping("/{monitorId}/statistics")
    public MonitorStatisticsResponse getStatistics(
            @PathVariable UUID monitorId) {

        return statisticsService.getStatistics(monitorId);
    }
}
