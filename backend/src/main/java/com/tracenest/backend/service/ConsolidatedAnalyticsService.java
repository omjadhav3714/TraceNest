
package com.tracenest.backend.service;

import com.tracenest.backend.dto.ConsolidatedAnalyticsResponse;
import com.tracenest.backend.projection.MonitoringStatsProjection;
import com.tracenest.backend.repository.ApiMonitorRepository;
import com.tracenest.backend.repository.IncidentRepository;
import com.tracenest.backend.repository.MonitoringResultRepository;
import com.tracenest.backend.repository.WebhookEventRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ConsolidatedAnalyticsService {

    private final ApiMonitorRepository monitorRepository;
    private final MonitoringResultRepository resultRepository;
    private final IncidentRepository incidentRepository;
    private final WebhookEventRepository webhookEventRepository;

    public ConsolidatedAnalyticsService(
            ApiMonitorRepository monitorRepository,
            MonitoringResultRepository resultRepository,
            IncidentRepository incidentRepository,
            WebhookEventRepository webhookEventRepository) {

        this.monitorRepository = monitorRepository;
        this.resultRepository = resultRepository;
        this.incidentRepository = incidentRepository;
        this.webhookEventRepository = webhookEventRepository;
    }

    @Transactional(readOnly = true)
    public ConsolidatedAnalyticsResponse getOverview(String range) {

        UUID ownerId = UUID.fromString(
                SecurityContextHolder.getContext()
                        .getAuthentication()
                        .getName()
        );

        LocalDateTime end = LocalDateTime.now();
        LocalDateTime start;

        switch (range.toLowerCase()) {
            case "24h" -> start = end.minusHours(24);
            case "7d" -> start = end.minusDays(7);
            case "30d" -> start = end.minusDays(30);
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid range. Allowed values: 24h, 7d, 30d"
            );
        }

        // Current monitor status
        long totalMonitors =
                monitorRepository.countByOwner_Id(ownerId);

        long upMonitors =
                monitorRepository.countByStatusAndOwner_Id("UP", ownerId);

        long downMonitors =
                monitorRepository.countByStatusAndOwner_Id("DOWN", ownerId);

        long unknownMonitors =
                monitorRepository.countByStatusAndOwner_Id("UNKNOWN", ownerId);

        // Monitoring statistics for selected period
        MonitoringStatsProjection stats =
                resultRepository.getStatisticsForPeriod(
                        ownerId, start, end
                );

        long totalChecks = stats.getTotalChecks() == null
                ? 0L : stats.getTotalChecks();

        long successfulChecks = stats.getSuccessfulChecks() == null
                ? 0L : stats.getSuccessfulChecks();

        long failedChecks = stats.getFailedChecks() == null
                ? 0L : stats.getFailedChecks();

        double uptimePercentage = totalChecks == 0
                ? 0.0
                : (successfulChecks * 100.0) / totalChecks;

        uptimePercentage =
                Math.round(uptimePercentage * 100.0) / 100.0;

        // Incident statistics for selected period
        long incidentsOpened =
                incidentRepository
                        .countByMonitor_Owner_IdAndStartedAtBetween(
                                ownerId, start, end
                        );

        long incidentsResolved =
                incidentRepository
                        .countByMonitor_Owner_IdAndResolvedAtBetween(
                                ownerId, start, end
                        );

        long activeIncidents =
                incidentRepository.countByMonitor_Owner_IdAndStatusIn(
                        ownerId,
                        List.of("OPEN", "ACKNOWLEDGED")
                );

        // Webhook events for selected period
        long webhookEvents =
                webhookEventRepository
                        .countByEndpoint_Owner_IdAndReceivedAtBetween(
                                ownerId, start, end
                        );

        return new ConsolidatedAnalyticsResponse(
                range,
                totalMonitors,
                upMonitors,
                downMonitors,
                unknownMonitors,
                totalChecks,
                successfulChecks,
                failedChecks,
                uptimePercentage,
                stats.getAverageResponseTimeMs(),
                incidentsOpened,
                incidentsResolved,
                activeIncidents,
                webhookEvents
        );
    }
}
