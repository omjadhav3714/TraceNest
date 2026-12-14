
package com.tracenest.backend.service;

import com.tracenest.backend.dto.WebhookEndpointCreatedResponse;
import com.tracenest.backend.dto.WebhookEndpointRequest;
import com.tracenest.backend.dto.WebhookEndpointSummaryResponse;
import com.tracenest.backend.entity.UserAccount;
import com.tracenest.backend.entity.WebhookEndpoint;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.UserAccountRepository;
import com.tracenest.backend.repository.WebhookEndpointRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class WebhookEndpointService {

    private final WebhookEndpointRepository repository;
    private final UserAccountRepository userAccountRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${tracenest.webhook.base-url:http://localhost:8080/api/webhooks/}")
    private String webhookBaseUrl;

    public WebhookEndpointService(
            WebhookEndpointRepository repository,
            UserAccountRepository userAccountRepository) {

        this.repository = repository;
        this.userAccountRepository = userAccountRepository;
    }

    private UUID getCurrentUserId() {
        String userId = SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();

        return UUID.fromString(userId);
    }

    private UserAccount getCurrentUser() {
        return userAccountRepository.findById(getCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User account not found"
                ));
    }

    @Transactional
    public WebhookEndpointCreatedResponse create(
            WebhookEndpointRequest request) {

        // Generate a cryptographically secure, URL-safe token.
        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(tokenBytes);

        WebhookEndpoint endpoint = new WebhookEndpoint();
        endpoint.setOwner(getCurrentUser());
        endpoint.setName(request.getName().trim());
        endpoint.setTokenHash(hashToken(token));

        WebhookEndpoint saved = repository.save(endpoint);

        // The raw token is returned only at creation time.
        return new WebhookEndpointCreatedResponse(
                saved.getId(),
                saved.getName(),
                webhookBaseUrl + token,
                saved.isActive(),
                saved.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<WebhookEndpointSummaryResponse> getAll() {

        return repository.findAllByOwner_IdOrderByCreatedAtDesc(
                        getCurrentUserId()
                )
                .stream()
                .map(endpoint -> new WebhookEndpointSummaryResponse(
                        endpoint.getId(),
                        endpoint.getName(),
                        endpoint.isActive(),
                        endpoint.getCreatedAt()
                ))
                .toList();
    }

    /**
     * Used by the public webhook receiver.
     * Authentication is performed using the unguessable webhook token,
     * not the logged-in user's JWT.
     */
    @Transactional(readOnly = true)
    public WebhookEndpoint getActiveEndpointByToken(String token) {

        String tokenHash = hashToken(token);

        WebhookEndpoint endpoint = repository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Webhook endpoint not found"
                ));

        if (!endpoint.isActive()) {
            throw new ResourceNotFoundException(
                    "Webhook endpoint is inactive"
            );
        }

        return endpoint;
    }

    /**
     * Used by authenticated endpoint operations.
     * Users can access only their own webhook endpoints.
     */
    @Transactional(readOnly = true)
    public WebhookEndpoint getById(UUID id) {

        return repository.findByIdAndOwner_Id(
                        id,
                        getCurrentUserId()
                )
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Webhook endpoint not found: " + id
                ));
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(
                    token.getBytes(StandardCharsets.UTF_8)
            );
            return HexFormat.of().formatHex(hash);
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Unable to hash webhook token",
                    exception
            );
        }
    }
}
