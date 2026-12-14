
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.WebhookEndpointCreatedResponse;
import com.tracenest.backend.dto.WebhookEndpointRequest;
import com.tracenest.backend.dto.WebhookEndpointSummaryResponse;
import com.tracenest.backend.service.WebhookEndpointService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/webhook-endpoints")
public class WebhookEndpointController {

    private final WebhookEndpointService service;

    public WebhookEndpointController(WebhookEndpointService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WebhookEndpointCreatedResponse create(
            @Valid @RequestBody WebhookEndpointRequest request) {
        return service.create(request);
    }

    @GetMapping
    public List<WebhookEndpointSummaryResponse> getAll() {
        return service.getAll();
    }
}
