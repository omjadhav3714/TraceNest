
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.MonitoringResultResponse;
import com.tracenest.backend.entity.MonitoringResult;
import com.tracenest.backend.service.ApiMonitorService;
import com.tracenest.backend.service.MonitoringEngineService;

import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/monitors")
public class MonitoringEngineController {

    private final MonitoringEngineService monitoringEngineService;
    private final ApiMonitorService monitorService;

    public MonitoringEngineController(
            MonitoringEngineService monitoringEngineService,
            ApiMonitorService monitorService) {
        this.monitoringEngineService = monitoringEngineService;
        this.monitorService = monitorService;
    }

    @PostMapping("/{monitorId}/check")
    public MonitoringResultResponse checkNow(
            @PathVariable UUID monitorId) {

        // Verify that this monitor belongs to the authenticated user.
        monitorService.getById(monitorId);

        MonitoringResult result =
                monitoringEngineService.checkNow(monitorId);

        return new MonitoringResultResponse(
                result.getId(),
                result.getMonitor().getId(),
                result.getStatus(),
                result.getHttpStatusCode(),
                result.getResponseTimeMs(),
                result.getErrorMessage(),
                result.getCheckedAt()
        );
    }
}
