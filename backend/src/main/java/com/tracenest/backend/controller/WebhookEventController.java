
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.WebhookEventDetailResponse;
import com.tracenest.backend.dto.WebhookEventSummaryResponse;
import com.tracenest.backend.service.WebhookEventService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
public class WebhookEventController {

    private final WebhookEventService eventService;

    public WebhookEventController(WebhookEventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping("/api/webhook-endpoints/{endpointId}/events")
    public List<WebhookEventSummaryResponse> getEvents(
            @PathVariable UUID endpointId) {
        return eventService.getEvents(endpointId);
    }

    @GetMapping("/api/webhook-events/{eventId}")
    public WebhookEventDetailResponse getEvent(
            @PathVariable UUID eventId) {
        return eventService.getEventById(eventId);
    }
}
