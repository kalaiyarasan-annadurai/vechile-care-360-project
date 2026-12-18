package com.vehiclecare360.vehicle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleCategoryRepository extends JpaRepository<VehicleCategory, UUID> {
    List<VehicleCategory> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    Optional<VehicleCategory> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<VehicleCategory> findByOrganizationIdAndCode(UUID organizationId, String code);
}
