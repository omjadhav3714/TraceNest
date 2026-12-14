package com.tracenest.backend.service;

import com.tracenest.backend.dto.DailyIncidentStatsResponse;
import com.tracenest.backend.repository.IncidentRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class IncidentAnalyticsService {

    private final IncidentRepository incidentRepository;

    public IncidentAnalyticsService(
            IncidentRepository incidentRepository) {
        this.incidentRepository = incidentRepository;
    }

    @Transactional(readOnly = true)
    public List<DailyIncidentStatsResponse> getDailyTrends(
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

        return incidentRepository.getDailyIncidentStatistics(
                        ownerId,
                        start,
                        end
                )
                .stream()
                .map(stats -> new DailyIncidentStatsResponse(
                        stats.getDay().toLocalDate(),
                        stats.getTotalIncidents(),
                        stats.getResolvedIncidents(),
                        stats.getAverageResolutionMinutes()
                ))
                .toList();
    }
}