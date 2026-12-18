package com.vehiclecare360.servicecatalog;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceCategoryRepository extends JpaRepository<ServiceCategory, UUID> {
    List<ServiceCategory> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    Optional<ServiceCategory> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<ServiceCategory> findByOrganizationIdAndCode(UUID organizationId, String code);
}
