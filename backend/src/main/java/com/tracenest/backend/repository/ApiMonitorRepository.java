
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.ApiMonitor;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiMonitorRepository
        extends JpaRepository<ApiMonitor, UUID> {

    // Existing dashboard functionality
    long countByStatus(String status);

    // Owner-specific queries
    List<ApiMonitor> findAllByOwner_IdOrderByCreatedAtDesc(UUID ownerId);

    Optional<ApiMonitor> findByIdAndOwner_Id(
            UUID monitorId,
            UUID ownerId
    );

    long countByStatusAndOwner_Id(String status, UUID ownerId);

    long countByOwner_Id(UUID ownerId);
}
