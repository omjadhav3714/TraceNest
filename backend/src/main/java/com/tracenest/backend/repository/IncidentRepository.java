
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.Incident;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.tracenest.backend.projection.DailyIncidentStatsProjection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;

public interface IncidentRepository
        extends JpaRepository<Incident, UUID> {

    // Find the latest active incident for a monitor.
    Optional<Incident>
    findFirstByMonitor_IdAndStatusInOrderByStartedAtDesc(
            UUID monitorId,
            List<String> statuses
    );

    // Retrieve incidents belonging to a particular user.
    List<Incident>
    findAllByMonitor_Owner_IdOrderByStartedAtDesc(
            UUID ownerId
    );

    // Retrieve incidents for one monitor, restricted to its owner.
    List<Incident>
    findAllByMonitor_IdAndMonitor_Owner_IdOrderByStartedAtDesc(
            UUID monitorId,
            UUID ownerId
    );

    // Find an incident only when it belongs to the specified user.
    Optional<Incident>
    findByIdAndMonitor_Owner_Id(
            UUID incidentId,
            UUID ownerId
    );

    // Count active incidents belonging to a user.
    long countByMonitor_Owner_IdAndStatusIn(
            UUID ownerId,
            List<String> statuses
    );

        @Query(value = """
        SELECT
            date_trunc('day', i.started_at) AS day,
            COUNT(*) AS "totalIncidents",
            SUM(
                CASE WHEN i.resolved_at IS NOT NULL
                THEN 1 ELSE 0 END
            ) AS "resolvedIncidents",
            AVG(
                CASE
                    WHEN i.resolved_at IS NOT NULL
                    THEN EXTRACT(EPOCH FROM
                        (i.resolved_at - i.started_at)
                    ) / 60.0
                    ELSE NULL
                END
            ) AS "averageResolutionMinutes"
        FROM incidents i
        JOIN api_monitors m
            ON m.id = i.monitor_id
        WHERE m.user_id = :ownerId
          AND i.started_at >= :start
          AND i.started_at <= :end
        GROUP BY date_trunc('day', i.started_at)
        ORDER BY day
        """, nativeQuery = true)
    List<DailyIncidentStatsProjection> getDailyIncidentStatistics(
            @Param("ownerId") UUID ownerId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

        // Incidents opened during a selected period
    long countByMonitor_Owner_IdAndStartedAtBetween(
            UUID ownerId,
            java.time.LocalDateTime start,
            java.time.LocalDateTime end
    );

    // Incidents resolved during a selected period
    long countByMonitor_Owner_IdAndResolvedAtBetween(
            UUID ownerId,
            java.time.LocalDateTime start,
            java.time.LocalDateTime end
    );
}
