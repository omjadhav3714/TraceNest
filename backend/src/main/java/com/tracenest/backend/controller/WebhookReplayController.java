
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.WebhookReplayRequest;
import com.tracenest.backend.dto.WebhookReplayResponse;
import com.tracenest.backend.service.WebhookReplayService;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/webhook-events/{eventId}/replays")
public class WebhookReplayController {

    private final WebhookReplayService replayService;

    public WebhookReplayController(WebhookReplayService replayService) {
        this.replayService = replayService;
    }

    @PostMapping
    public WebhookReplayResponse replay(
            @PathVariable UUID eventId,
            @Valid @RequestBody WebhookReplayRequest request) {

        return replayService.replay(eventId, request);
    }

    @GetMapping
    public List<WebhookReplayResponse> getReplayHistory(
            @PathVariable UUID eventId) {

        return replayService.getReplayHistory(eventId);
    }
}
