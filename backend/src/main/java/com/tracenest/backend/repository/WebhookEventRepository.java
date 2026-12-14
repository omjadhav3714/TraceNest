
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.WebhookEvent;
import com.tracenest.backend.projection.WebhookHourlyStatsProjection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WebhookEventRepository
        extends JpaRepository<WebhookEvent, UUID> {

    List<WebhookEvent>
    findTop50ByEndpoint_IdAndEndpoint_Owner_IdOrderByReceivedAtDesc(
            UUID endpointId,
            UUID ownerId
    );

    Optional<WebhookEvent> findByIdAndEndpoint_Owner_Id(
            UUID eventId,
            UUID ownerId
    );

    // Individual endpoint analytics
    long countByEndpoint_Id(UUID endpointId);

    long countByEndpoint_IdAndReceivedAtAfter(
            UUID endpointId,
            LocalDateTime since
    );

    long countByEndpoint_IdAndReceivedAtBetween(
            UUID endpointId,
            LocalDateTime start,
            LocalDateTime end
    );

    Optional<WebhookEvent> findTopByEndpoint_IdOrderByReceivedAtDesc(
            UUID endpointId
    );

    // User-specific global analytics
    long countByEndpoint_Owner_Id(UUID ownerId);

    long countByEndpoint_Owner_IdAndReceivedAtAfter(
            UUID ownerId,
            LocalDateTime since
    );

    long countByEndpoint_Owner_IdAndReceivedAtBetween(
            UUID ownerId,
            LocalDateTime start,
            LocalDateTime end
    );

    Optional<WebhookEvent>
    findTopByEndpoint_Owner_IdOrderByReceivedAtDesc(UUID ownerId);

    // Hourly statistics for an individual endpoint
    @Query(value = """
        SELECT
            date_trunc('hour', received_at) AS hour,
            COUNT(*) AS eventCount
        FROM webhook_events
        WHERE endpoint_id = :endpointId
          AND received_at >= :since
        GROUP BY date_trunc('hour', received_at)
        ORDER BY hour
        """, nativeQuery = true)
    List<WebhookHourlyStatsProjection> getHourlyStats(
            @Param("endpointId") UUID endpointId,
            @Param("since") LocalDateTime since
    );

    // Hourly statistics across only the logged-in user's endpoints
    @Query(value = """
        SELECT
            date_trunc('hour', event.received_at) AS hour,
            COUNT(*) AS eventCount
        FROM webhook_events event
        JOIN webhook_endpoints endpoint
            ON endpoint.id = event.endpoint_id
        WHERE endpoint.user_id = :ownerId
          AND event.received_at >= :since
        GROUP BY date_trunc('hour', event.received_at)
        ORDER BY hour
        """, nativeQuery = true)
    List<WebhookHourlyStatsProjection> getGlobalHourlyStats(
            @Param("ownerId") UUID ownerId,
            @Param("since") LocalDateTime since
    );

        // Daily webhook event statistics for the logged-in user
    @Query(value = """
        SELECT
            date_trunc('day', event.received_at) AS hour,
            COUNT(*) AS "eventCount"
        FROM webhook_events event
        JOIN webhook_endpoints endpoint
            ON endpoint.id = event.endpoint_id
        WHERE endpoint.user_id = :ownerId
          AND event.received_at >= :start
          AND event.received_at <= :end
        GROUP BY date_trunc('day', event.received_at)
        ORDER BY hour
        """, nativeQuery = true)
    List<WebhookHourlyStatsProjection> getDailyGlobalStats(
            @Param("ownerId") UUID ownerId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );
}
