
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.WebhookEventReceivedResponse;
import com.tracenest.backend.service.WebhookEventService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/webhooks")
public class WebhookReceiverController {

    private static final int MAX_PAYLOAD_SIZE = 1024 * 1024;

    private final WebhookEventService eventService;

    public WebhookReceiverController(WebhookEventService eventService) {
        this.eventService = eventService;
    }

    @RequestMapping(
        path = "/{token}",
        method = {
            RequestMethod.POST,
            RequestMethod.PUT,
            RequestMethod.PATCH
        }
    )
    public ResponseEntity<WebhookEventReceivedResponse> receive(
            @PathVariable String token,
            HttpServletRequest request) throws IOException {

        byte[] body = request.getInputStream()
                .readNBytes(MAX_PAYLOAD_SIZE + 1);

        if (body.length > MAX_PAYLOAD_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "Webhook payload cannot exceed 1 MB"
            );
        }

        String payload = new String(body, StandardCharsets.UTF_8);

        Map<String, String> headers = extractHeaders(request);

        WebhookEventReceivedResponse response = eventService.capture(
                token,
                request.getMethod(),
                headers,
                payload,
                request.getContentType(),
                request.getRemoteAddr()
        );

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    private Map<String, String> extractHeaders(HttpServletRequest request) {

        Map<String, String> headers = new LinkedHashMap<>();

        Enumeration<String> names = request.getHeaderNames();

        if (names == null) {
            return headers;
        }

        while (names.hasMoreElements()) {
            String name = names.nextElement();

            // Never persist common credential-bearing headers in clear text.
            if (name.equalsIgnoreCase("authorization")
                    || name.equalsIgnoreCase("cookie")
                    || name.equalsIgnoreCase("set-cookie")
                    || name.equalsIgnoreCase("x-api-key")) {
                headers.put(name, "[REDACTED]");
            } else {
                headers.put(
                        name,
                        Collections.list(request.getHeaders(name)).toString()
                );
            }
        }

        return headers;
    }
}
