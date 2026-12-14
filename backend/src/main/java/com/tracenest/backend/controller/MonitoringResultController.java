
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.MonitoringResultResponse;
import com.tracenest.backend.entity.MonitoringResult;
import com.tracenest.backend.repository.MonitoringResultRepository;
import com.tracenest.backend.service.ApiMonitorService;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/monitors")
public class MonitoringResultController {

    private final MonitoringResultRepository resultRepository;
    private final ApiMonitorService monitorService;

    public MonitoringResultController(
            MonitoringResultRepository resultRepository,
            ApiMonitorService monitorService) {
        this.resultRepository = resultRepository;
        this.monitorService = monitorService;
    }

    @GetMapping("/{monitorId}/history")
    public List<MonitoringResultResponse> getHistory(
            @PathVariable UUID monitorId) {

        monitorService.getById(monitorId);

        return resultRepository
                .findTop20ByMonitor_IdOrderByCheckedAtDesc(monitorId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private MonitoringResultResponse toResponse(MonitoringResult result) {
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
