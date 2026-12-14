
package com.tracenest.backend.service;

import tools.jackson.databind.ObjectMapper;

import com.tracenest.backend.dto.WebhookEventReceivedResponse;
import com.tracenest.backend.dto.WebhookEventDetailResponse;
import com.tracenest.backend.dto.WebhookEventSummaryResponse;

import com.tracenest.backend.entity.WebhookEndpoint;
import com.tracenest.backend.entity.WebhookEvent;

import com.tracenest.backend.exception.ResourceNotFoundException;

import com.tracenest.backend.repository.WebhookEventRepository;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class WebhookEventService {

    private final WebhookEndpointService endpointService;
    private final WebhookEventRepository eventRepository;
    private final ObjectMapper objectMapper;

    public WebhookEventService(
            WebhookEndpointService endpointService,
            WebhookEventRepository eventRepository,
            ObjectMapper objectMapper) {

        this.endpointService = endpointService;
        this.eventRepository = eventRepository;
        this.objectMapper = objectMapper;
    }

    private UUID getCurrentUserId() {

        String userId = SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();

        return UUID.fromString(userId);
    }

    /**
     * Public webhook receiver.
     * Uses the unique webhook token instead of JWT authentication.
     */
    @Transactional
    public WebhookEventReceivedResponse capture(
            String token,
            String method,
            Map<String, String> headers,
            String payload,
            String contentType,
            String sourceIp) {

        WebhookEndpoint endpoint =
                endpointService.getActiveEndpointByToken(token);

        try {
            WebhookEvent event = new WebhookEvent();

            event.setEndpoint(endpoint);
            event.setMethod(method);
            event.setHeadersJson(
                    objectMapper.writeValueAsString(headers)
            );
            event.setPayload(payload);
            event.setContentType(contentType);
            event.setSourceIp(sourceIp);

            WebhookEvent saved = eventRepository.save(event);

            return new WebhookEventReceivedResponse(
                    saved.getId(),
                    "Webhook event received successfully",
                    saved.getReceivedAt()
            );

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Unable to save webhook event",
                    exception
            );
        }
    }

    /**
     * Returns events only for an endpoint owned by the current user.
     */
    @Transactional(readOnly = true)
    public List<WebhookEventSummaryResponse> getEvents(
            UUID endpointId) {

        UUID currentUserId = getCurrentUserId();

        // Verify endpoint ownership first.
        endpointService.getById(endpointId);

        return eventRepository
                .findTop50ByEndpoint_IdAndEndpoint_Owner_IdOrderByReceivedAtDesc(
                        endpointId,
                        currentUserId
                )
                .stream()
                .map(event -> new WebhookEventSummaryResponse(
                        event.getId(),
                        event.getMethod(),
                        event.getContentType(),
                        event.getSourceIp(),
                        event.getReceivedAt()
                ))
                .toList();
    }

    /**
     * Returns event details only when its endpoint belongs to the user.
     */
    @Transactional(readOnly = true)
    public WebhookEventDetailResponse getEventById(UUID eventId) {

        UUID currentUserId = getCurrentUserId();

        WebhookEvent event = eventRepository
                .findByIdAndEndpoint_Owner_Id(
                        eventId,
                        currentUserId
                )
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Webhook event not found: " + eventId
                        ));

        try {
            Map<String, String> headers = objectMapper.readValue(
                    event.getHeadersJson(),
                    objectMapper.getTypeFactory()
                            .constructMapType(
                                    java.util.LinkedHashMap.class,
                                    String.class,
                                    String.class
                            )
            );

            return new WebhookEventDetailResponse(
                    event.getId(),
                    event.getEndpoint().getId(),
                    event.getEndpoint().getName(),
                    event.getMethod(),
                    headers,
                    event.getPayload(),
                    event.getContentType(),
                    event.getSourceIp(),
                    event.getReceivedAt()
            );

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Unable to read webhook event headers",
                    exception
            );
        }
    }
}
