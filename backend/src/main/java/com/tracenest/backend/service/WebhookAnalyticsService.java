
package com.tracenest.backend.service;

import com.tracenest.backend.dto.WebhookAnalyticsResponse;
import com.tracenest.backend.dto.WebhookHourlyStatsResponse;
import com.tracenest.backend.entity.WebhookEndpoint;
import com.tracenest.backend.entity.WebhookEvent;
import com.tracenest.backend.projection.WebhookHourlyStatsProjection;
import com.tracenest.backend.repository.WebhookEventRepository;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class WebhookAnalyticsService {

    private final WebhookEndpointService endpointService;
    private final WebhookEventRepository eventRepository;

    public WebhookAnalyticsService(
            WebhookEndpointService endpointService,
            WebhookEventRepository eventRepository) {
        this.endpointService = endpointService;
        this.eventRepository = eventRepository;
    }

    private UUID getCurrentUserId() {
        return UUID.fromString(
                SecurityContextHolder.getContext()
                        .getAuthentication()
                        .getName()
        );
    }

    @Transactional(readOnly = true)
    public WebhookAnalyticsResponse getEndpointAnalytics(UUID endpointId) {

        // Ownership is validated here.
        WebhookEndpoint endpoint = endpointService.getById(endpointId);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime last24Hours = now.minusHours(24);

        long totalEvents = eventRepository.countByEndpoint_Id(endpointId);

        long eventsToday =
                eventRepository.countByEndpoint_IdAndReceivedAtBetween(
                        endpointId, todayStart, now);

        long eventsLast24Hours =
                eventRepository.countByEndpoint_IdAndReceivedAtAfter(
                        endpointId, last24Hours);

        LocalDateTime lastEventAt = eventRepository
                .findTopByEndpoint_IdOrderByReceivedAtDesc(endpointId)
                .map(WebhookEvent::getReceivedAt)
                .orElse(null);

        List<WebhookHourlyStatsResponse> hourlyStats =
                eventRepository.getHourlyStats(endpointId, last24Hours)
                        .stream()
                        .map(this::toHourlyResponse)
                        .toList();

        return new WebhookAnalyticsResponse(
                endpoint.getId(),
                endpoint.getName(),
                totalEvents,
                eventsToday,
                eventsLast24Hours,
                lastEventAt,
                hourlyStats
        );
    }

    @Transactional(readOnly = true)
    public WebhookAnalyticsResponse getGlobalAnalytics() {

        UUID ownerId = getCurrentUserId();

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime last24Hours = now.minusHours(24);

        // All queries are restricted to the logged-in user's endpoints.
        long totalEvents =
                eventRepository.countByEndpoint_Owner_Id(ownerId);

        long eventsToday =
                eventRepository.countByEndpoint_Owner_IdAndReceivedAtBetween(
                        ownerId, todayStart, now);

        long eventsLast24Hours =
                eventRepository.countByEndpoint_Owner_IdAndReceivedAtAfter(
                        ownerId, last24Hours);

        LocalDateTime lastEventAt = eventRepository
                .findTopByEndpoint_Owner_IdOrderByReceivedAtDesc(ownerId)
                .map(WebhookEvent::getReceivedAt)
                .orElse(null);

        List<WebhookHourlyStatsResponse> hourlyStats =
                eventRepository.getGlobalHourlyStats(ownerId, last24Hours)
                        .stream()
                        .map(this::toHourlyResponse)
                        .toList();

        return new WebhookAnalyticsResponse(
                null,
                null,
                totalEvents,
                eventsToday,
                eventsLast24Hours,
                lastEventAt,
                hourlyStats
        );
    }

    private WebhookHourlyStatsResponse toHourlyResponse(
            WebhookHourlyStatsProjection projection) {

        return new WebhookHourlyStatsResponse(
                projection.getHour(),
                projection.getEventCount()
        );
    }
}
