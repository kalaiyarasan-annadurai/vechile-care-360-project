package com.vehiclecare360.servicecatalog;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceItemRepository extends JpaRepository<ServiceItem, UUID> {
    List<ServiceItem> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    Optional<ServiceItem> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<ServiceItem> findByOrganizationIdAndServiceCode(UUID organizationId, String serviceCode);
}
