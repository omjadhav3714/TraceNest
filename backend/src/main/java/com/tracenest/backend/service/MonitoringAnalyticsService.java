package com.tracenest.backend.service;

import com.tracenest.backend.dto.DailyMonitoringStatsResponse;
import com.tracenest.backend.repository.MonitoringResultRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class MonitoringAnalyticsService {

    private final MonitoringResultRepository resultRepository;

    public MonitoringAnalyticsService(
            MonitoringResultRepository resultRepository) {
        this.resultRepository = resultRepository;
    }

    @Transactional(readOnly = true)
    public List<DailyMonitoringStatsResponse> getDailyTrends(
            String range) {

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

        return resultRepository.getDailyStatistics(
                        ownerId,
                        start,
                        end
                )
                .stream()
                .map(stats -> new DailyMonitoringStatsResponse(
                        stats.getDay().toLocalDate(),
                        stats.getTotalChecks(),
                        stats.getSuccessfulChecks(),
                        stats.getFailedChecks(),
                        stats.getAverageResponseTimeMs()
                ))
                .toList();
    }
}