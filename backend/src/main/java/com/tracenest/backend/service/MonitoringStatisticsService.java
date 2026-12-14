
package com.tracenest.backend.service;

import com.tracenest.backend.dto.MonitorStatisticsResponse;
import com.tracenest.backend.entity.ApiMonitor;
import com.tracenest.backend.projection.MonitoringStatsProjection;
import com.tracenest.backend.repository.MonitoringResultRepository;

import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class MonitoringStatisticsService {

    private final ApiMonitorService monitorService;
    private final MonitoringResultRepository resultRepository;

    public MonitoringStatisticsService(
            ApiMonitorService monitorService,
            MonitoringResultRepository resultRepository) {
        this.monitorService = monitorService;
        this.resultRepository = resultRepository;
    }

    public MonitorStatisticsResponse getStatistics(UUID monitorId) {

        ApiMonitor monitor = monitorService.getById(monitorId);

        MonitoringStatsProjection stats =
                resultRepository.getStatistics(monitorId);

        long total = stats.getTotalChecks();
        long successful = stats.getSuccessfulChecks();
        long failed = stats.getFailedChecks();

        double uptime = total == 0
                ? 0.0
                : (successful * 100.0) / total;

        return new MonitorStatisticsResponse(
                monitor.getId(),
                monitor.getName(),
                monitor.getStatus(),
                total,
                successful,
                failed,
                Math.round(uptime * 100.0) / 100.0,
                stats.getAverageResponseTimeMs(),
                stats.getLastCheckedAt()
        );
    }
}
