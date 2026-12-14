
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.WebhookReplay;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WebhookReplayRepository
        extends JpaRepository<WebhookReplay, UUID> {

    List<WebhookReplay>
    findTop50ByEvent_IdAndEvent_Endpoint_Owner_IdOrderByReplayedAtDesc(
            UUID eventId,
            UUID ownerId
    );
}
