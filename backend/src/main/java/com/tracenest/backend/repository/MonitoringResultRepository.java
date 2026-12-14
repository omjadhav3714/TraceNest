
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.MonitoringResult;
import com.tracenest.backend.projection.MonitoringStatsProjection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.tracenest.backend.projection.DailyMonitoringStatsProjection;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MonitoringResultRepository
        extends JpaRepository<MonitoringResult, UUID> {

    List<MonitoringResult> findTop20ByMonitor_IdOrderByCheckedAtDesc(
            UUID monitorId
    );

    Optional<MonitoringResult>
    findTopByMonitor_IdOrderByCheckedAtDesc(UUID monitorId);

    @Query("""
        SELECT
            COUNT(r) AS totalChecks,
            COALESCE(SUM(
                CASE WHEN r.status = 'UP' THEN 1 ELSE 0 END
            ), 0) AS successfulChecks,
            COALESCE(SUM(
                CASE WHEN r.status = 'DOWN' THEN 1 ELSE 0 END
            ), 0) AS failedChecks,
            AVG(r.responseTimeMs) AS averageResponseTimeMs,
            MAX(r.checkedAt) AS lastCheckedAt
        FROM MonitoringResult r
        WHERE r.monitor.id = :monitorId
        """)
    MonitoringStatsProjection getStatistics(
            @Param("monitorId") UUID monitorId
    );

    @Query("""
        SELECT
            COUNT(r) AS totalChecks,
            COALESCE(SUM(
                CASE WHEN r.status = 'UP' THEN 1 ELSE 0 END
            ), 0) AS successfulChecks,
            COALESCE(SUM(
                CASE WHEN r.status = 'DOWN' THEN 1 ELSE 0 END
            ), 0) AS failedChecks,
            AVG(r.responseTimeMs) AS averageResponseTimeMs,
            MAX(r.checkedAt) AS lastCheckedAt
        FROM MonitoringResult r
        WHERE r.monitor.owner.id = :ownerId
        """)
    MonitoringStatsProjection getDashboardStatistics(
            @Param("ownerId") UUID ownerId
    );


    @Query("""
        SELECT
            COUNT(r) AS totalChecks,
            COALESCE(SUM(
                CASE WHEN r.status = 'UP' THEN 1 ELSE 0 END
            ), 0) AS successfulChecks,
            COALESCE(SUM(
                CASE WHEN r.status = 'DOWN' THEN 1 ELSE 0 END
            ), 0) AS failedChecks,
            AVG(r.responseTimeMs) AS averageResponseTimeMs,
            MAX(r.checkedAt) AS lastCheckedAt
        FROM MonitoringResult r
        WHERE r.monitor.owner.id = :ownerId
          AND r.checkedAt >= :start
          AND r.checkedAt <= :end
        """)
    MonitoringStatsProjection getStatisticsForPeriod(
            @Param("ownerId") UUID ownerId,
            @Param("start") java.time.LocalDateTime start,
            @Param("end") java.time.LocalDateTime end
    );

        @Query(value = """
        SELECT
            date_trunc('day', r.checked_at) AS day,
            COUNT(*) AS "totalChecks",
            SUM(CASE WHEN r.status = 'UP' THEN 1 ELSE 0 END)
                AS "successfulChecks",
            SUM(CASE WHEN r.status = 'DOWN' THEN 1 ELSE 0 END)
                AS "failedChecks",
            AVG(r.response_time_ms) AS "averageResponseTimeMs"
        FROM monitoring_results r
        JOIN api_monitors m
            ON m.id = r.monitor_id
        WHERE m.user_id = :ownerId
          AND r.checked_at >= :start
          AND r.checked_at <= :end
        GROUP BY date_trunc('day', r.checked_at)
        ORDER BY day
        """, nativeQuery = true)
    List<DailyMonitoringStatsProjection> getDailyStatistics(
            @Param("ownerId") UUID ownerId,
            @Param("start") java.time.LocalDateTime start,
            @Param("end") java.time.LocalDateTime end
    );
}
