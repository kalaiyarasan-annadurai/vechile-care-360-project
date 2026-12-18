package com.vehiclecare360.common.storage;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentAttachmentRepository extends JpaRepository<DocumentAttachment, UUID> {
    List<DocumentAttachment> findByOrganizationIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(
            UUID organizationId, String entityType, UUID entityId);

    Optional<DocumentAttachment> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
