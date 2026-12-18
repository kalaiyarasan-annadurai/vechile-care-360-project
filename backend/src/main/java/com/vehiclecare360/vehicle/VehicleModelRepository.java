package com.vehiclecare360.vehicle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleModelRepository extends JpaRepository<VehicleModel, UUID> {
    List<VehicleModel> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    List<VehicleModel> findByOrganizationIdAndBrandIdOrderByNameAsc(UUID organizationId, UUID brandId);
    Optional<VehicleModel> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
