package com.vehiclecare360.vehicle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleBrandRepository extends JpaRepository<VehicleBrand, UUID> {
    List<VehicleBrand> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    Optional<VehicleBrand> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<VehicleBrand> findByOrganizationIdAndNameIgnoreCase(UUID organizationId, String name);
}
