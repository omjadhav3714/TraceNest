
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.ApiEnvironment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiEnvironmentRepository
        extends JpaRepository<ApiEnvironment, UUID> {

    List<ApiEnvironment> findAllByOwner_IdOrderByUpdatedAtDesc(
            UUID ownerId
    );

    Optional<ApiEnvironment> findByIdAndOwner_Id(
            UUID environmentId,
            UUID ownerId
    );
}
