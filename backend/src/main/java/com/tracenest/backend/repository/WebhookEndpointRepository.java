
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.WebhookEndpoint;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WebhookEndpointRepository
        extends JpaRepository<WebhookEndpoint, UUID> {

    Optional<WebhookEndpoint> findByTokenHash(String tokenHash);

    List<WebhookEndpoint> findAllByOwner_IdOrderByCreatedAtDesc(
            UUID ownerId
    );

    Optional<WebhookEndpoint> findByIdAndOwner_Id(
            UUID endpointId,
            UUID ownerId
    );
}
