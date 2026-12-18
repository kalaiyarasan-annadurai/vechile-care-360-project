package com.vehiclecare360.washmanagement;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WashServiceItemRepository extends JpaRepository<WashServiceItem, UUID> {
    List<WashServiceItem> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    Optional<WashServiceItem> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<WashServiceItem> findByOrganizationIdAndCode(UUID organizationId, String code);
}
