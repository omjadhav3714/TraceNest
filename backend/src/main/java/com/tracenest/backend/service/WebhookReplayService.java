
package com.tracenest.backend.service;

import com.tracenest.backend.dto.WebhookReplayRequest;
import com.tracenest.backend.dto.WebhookReplayResponse;
import com.tracenest.backend.entity.WebhookEvent;
import com.tracenest.backend.entity.WebhookReplay;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.WebhookEventRepository;
import com.tracenest.backend.repository.WebhookReplayRepository;
import com.tracenest.backend.security.UrlSafetyValidator;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Service
public class WebhookReplayService {

    private final WebhookEventRepository eventRepository;
    private final WebhookReplayRepository replayRepository;
    private final UrlSafetyValidator urlSafetyValidator;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    public WebhookReplayService(
            WebhookEventRepository eventRepository,
            WebhookReplayRepository replayRepository,
            UrlSafetyValidator urlSafetyValidator) {

        this.eventRepository = eventRepository;
        this.replayRepository = replayRepository;
        this.urlSafetyValidator = urlSafetyValidator;
    }

    private UUID getCurrentUserId() {
        String userId = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        return UUID.fromString(userId);
    }

    @Transactional
    public WebhookReplayResponse replay(
            UUID eventId,
            WebhookReplayRequest request) {

        UUID ownerId = getCurrentUserId();

        // Only load events belonging to the logged-in user.
        WebhookEvent event = eventRepository
                .findByIdAndEndpoint_Owner_Id(eventId, ownerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Webhook event not found: " + eventId
                        ));

        WebhookReplay replay = new WebhookReplay();
        replay.setEvent(event);
        replay.setDestinationUrl(request.destinationUrl());
        replay.setStatus("FAILED");

        long startTime = System.nanoTime();

        try {
            urlSafetyValidator.validate(request.destinationUrl());

            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(request.destinationUrl()))
                    .timeout(Duration.ofSeconds(15));

            String payload = event.getPayload() == null
                    ? ""
                    : event.getPayload();

            builder.method(
                    event.getMethod(),
                    HttpRequest.BodyPublishers.ofString(payload)
            );

            if (event.getContentType() != null
                    && !event.getContentType().isBlank()) {

                builder.header("Content-Type", event.getContentType());
            }

            if (request.headers() != null) {

                if (request.headers().size() > 30) {
                    throw new IllegalArgumentException(
                            "Maximum 30 custom headers are allowed");
                }

                for (var header : request.headers().entrySet()) {

                    String name = header.getKey();
                    String value = header.getValue();

                    if (name == null || value == null
                            || name.isBlank()
                            || name.length() > 100
                            || value.length() > 2000
                            || name.contains("\r")
                            || name.contains("\n")
                            || value.contains("\r")
                            || value.contains("\n")) {

                        throw new IllegalArgumentException(
                                "Invalid custom header");
                    }

                    if (name.equalsIgnoreCase("host")
                            || name.equalsIgnoreCase("content-length")
                            || name.equalsIgnoreCase("connection")
                            || name.equalsIgnoreCase("transfer-encoding")) {

                        throw new IllegalArgumentException(
                                "This header cannot be overridden: " + name);
                    }

                    if (name.equalsIgnoreCase("content-type")) {
                        builder.setHeader(name, value);
                        continue;
                    }

                    builder.header(name, value);
                }
            }

            HttpResponse<Void> response = httpClient.send(
                    builder.build(),
                    HttpResponse.BodyHandlers.discarding()
            );

            replay.setResponseStatusCode(response.statusCode());

            replay.setStatus(
                    response.statusCode() >= 200
                            && response.statusCode() < 400
                            ? "SUCCESS"
                            : "FAILED"
            );

            if (replay.getStatus().equals("FAILED")) {
                replay.setErrorMessage(
                        "Destination returned HTTP " + response.statusCode());
            }

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();
            replay.setErrorMessage("Replay was interrupted");

        } catch (Exception exception) {

            replay.setErrorMessage(safeMessage(exception));
        }

        replay.setResponseTimeMs(
                (System.nanoTime() - startTime) / 1_000_000
        );

        WebhookReplay saved = replayRepository.save(replay);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<WebhookReplayResponse> getReplayHistory(UUID eventId) {

        UUID ownerId = getCurrentUserId();

        // Verify that the event belongs to the current user.
        eventRepository.findByIdAndEndpoint_Owner_Id(eventId, ownerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Webhook event not found: " + eventId
                        ));

        // Return only replay records belonging to that user's event.
        return replayRepository
                .findTop50ByEvent_IdAndEvent_Endpoint_Owner_IdOrderByReplayedAtDesc(
                        eventId,
                        ownerId
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private WebhookReplayResponse toResponse(WebhookReplay replay) {

        return new WebhookReplayResponse(
                replay.getId(),
                replay.getEvent().getId(),
                replay.getDestinationUrl(),
                replay.getStatus(),
                replay.getResponseStatusCode(),
                replay.getResponseTimeMs(),
                replay.getErrorMessage(),
                replay.getReplayedAt()
        );
    }

    private String safeMessage(Exception exception) {

        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            message = exception.getClass().getSimpleName();
        }

        return message.length() > 1000
                ? message.substring(0, 1000)
                : message;
    }
}
