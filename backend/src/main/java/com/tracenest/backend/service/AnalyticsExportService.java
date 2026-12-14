
package com.tracenest.backend.service;

import com.tracenest.backend.projection.DailyIncidentStatsProjection;
import com.tracenest.backend.projection.DailyMonitoringStatsProjection;
import com.tracenest.backend.projection.WebhookHourlyStatsProjection;
import com.tracenest.backend.repository.IncidentRepository;
import com.tracenest.backend.repository.MonitoringResultRepository;
import com.tracenest.backend.repository.WebhookEventRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class AnalyticsExportService {

    private final MonitoringResultRepository monitoringRepository;
    private final IncidentRepository incidentRepository;
    private final WebhookEventRepository webhookRepository;

    public AnalyticsExportService(
            MonitoringResultRepository monitoringRepository,
            IncidentRepository incidentRepository,
            WebhookEventRepository webhookRepository) {

        this.monitoringRepository = monitoringRepository;
        this.incidentRepository = incidentRepository;
        this.webhookRepository = webhookRepository;
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(String range) {

        UUID ownerId = UUID.fromString(
                SecurityContextHolder.getContext()
                        .getAuthentication()
                        .getName()
        );

        LocalDateTime end = LocalDateTime.now();
        LocalDateTime start;

        if (range == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid range. Allowed values: 24h, 7d, 30d"
            );
        }

        switch (range.toLowerCase(Locale.ROOT)) {
            case "24h" -> start = end.minusHours(24);
            case "7d" -> start = end.minusDays(7);
            case "30d" -> start = end.minusDays(30);
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid range. Allowed values: 24h, 7d, 30d"
            );
        }

        Map<LocalDate, DailyMonitoringStatsProjection> monitoring =
                new TreeMap<>();

        for (DailyMonitoringStatsProjection stats :
                monitoringRepository.getDailyStatistics(
                        ownerId, start, end)) {

            monitoring.put(stats.getDay().toLocalDate(), stats);
        }

        Map<LocalDate, DailyIncidentStatsProjection> incidents =
                new TreeMap<>();

        for (DailyIncidentStatsProjection stats :
                incidentRepository.getDailyIncidentStatistics(
                        ownerId, start, end)) {

            incidents.put(stats.getDay().toLocalDate(), stats);
        }

        Map<LocalDate, Long> webhooks = new TreeMap<>();

        for (WebhookHourlyStatsProjection stats :
                webhookRepository.getDailyGlobalStats(
                        ownerId, start, end)) {

            webhooks.put(
                    stats.getHour().toLocalDate(),
                    stats.getEventCount()
            );
        }

        StringBuilder csv = new StringBuilder();

        csv.append(
                "Date,Total Checks,Successful Checks,Failed Checks,"
                + "Uptime Percentage,Average Response Time (ms),"
                + "Incidents Opened,Incidents Resolved,"
                + "Average Resolution Time (minutes),Webhook Events\n"
        );

        LocalDate firstDate = start.toLocalDate();
        LocalDate lastDate = end.toLocalDate();

        for (LocalDate date = firstDate;
             !date.isAfter(lastDate);
             date = date.plusDays(1)) {

            DailyMonitoringStatsProjection m = monitoring.get(date);
            DailyIncidentStatsProjection i = incidents.get(date);

            long totalChecks = m == null
                    ? 0L : m.getTotalChecks();

            long successfulChecks = m == null
                    ? 0L : m.getSuccessfulChecks();

            long failedChecks = m == null
                    ? 0L : m.getFailedChecks();

            double uptime = totalChecks == 0
                    ? 0.0
                    : (successfulChecks * 100.0) / totalChecks;

            Double averageResponse = m == null
                    ? null : m.getAverageResponseTimeMs();

            long incidentsOpened = i == null
                    ? 0L : i.getTotalIncidents();

            long incidentsResolved = i == null
                    ? 0L : i.getResolvedIncidents();

            Double averageResolution = i == null
                    ? null : i.getAverageResolutionMinutes();

            long webhookEvents = webhooks.getOrDefault(date, 0L);

            csv.append(date).append(',')
                    .append(totalChecks).append(',')
                    .append(successfulChecks).append(',')
                    .append(failedChecks).append(',')
                    .append(String.format(
                            Locale.ROOT, "%.2f", uptime))
                    .append(',')
                    .append(averageResponse == null
                            ? "" : averageResponse)
                    .append(',')
                    .append(incidentsOpened).append(',')
                    .append(incidentsResolved).append(',')
                    .append(averageResolution == null
                            ? "" : averageResolution)
                    .append(',')
                    .append(webhookEvents)
                    .append('\n');
        }

        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }
}
