
package com.tracenest.backend.service;

import com.tracenest.backend.dto.DashboardOverviewResponse;
import com.tracenest.backend.projection.MonitoringStatsProjection;
import com.tracenest.backend.repository.ApiMonitorRepository;
import com.tracenest.backend.repository.MonitoringResultRepository;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class DashboardService {

    private final ApiMonitorRepository monitorRepository;
    private final MonitoringResultRepository resultRepository;

    public DashboardService(
            ApiMonitorRepository monitorRepository,
            MonitoringResultRepository resultRepository) {

        this.monitorRepository = monitorRepository;
        this.resultRepository = resultRepository;
    }

    public DashboardOverviewResponse getOverview() {

        UUID userId = UUID.fromString(
                SecurityContextHolder.getContext()
                        .getAuthentication()
                        .getName()
        );

        long totalMonitors =
                monitorRepository.countByOwner_Id(userId);

        long upMonitors =
                monitorRepository.countByStatusAndOwner_Id("UP", userId);

        long downMonitors =
                monitorRepository.countByStatusAndOwner_Id("DOWN", userId);

        long unknownMonitors =
                monitorRepository.countByStatusAndOwner_Id("UNKNOWN", userId);

        MonitoringStatsProjection stats =
                resultRepository.getDashboardStatistics(userId);

        Long totalChecks = stats.getTotalChecks();
        Long successfulChecks = stats.getSuccessfulChecks();
        Long failedChecks = stats.getFailedChecks();

        double uptimePercentage = 0.0;

        if (totalChecks != null && totalChecks > 0) {
            uptimePercentage =
                    (successfulChecks * 100.0) / totalChecks;
        }

        uptimePercentage =
                Math.round(uptimePercentage * 100.0) / 100.0;

        return new DashboardOverviewResponse(
                totalMonitors,
                upMonitors,
                downMonitors,
                unknownMonitors,
                totalChecks,
                successfulChecks,
                failedChecks,
                uptimePercentage,
                stats.getAverageResponseTimeMs(),
                stats.getLastCheckedAt()
        );
    }
}
