
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.ApiRequestExecution;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiRequestExecutionRepository
        extends JpaRepository<ApiRequestExecution, UUID> {

    List<ApiRequestExecution>
    findTop50BySavedRequest_IdAndSavedRequest_Owner_IdOrderByExecutedAtDesc(
            UUID requestId,
            UUID ownerId
    );

    Optional<ApiRequestExecution>
    findByIdAndSavedRequest_Owner_Id(
            UUID executionId,
            UUID ownerId
    );
}
