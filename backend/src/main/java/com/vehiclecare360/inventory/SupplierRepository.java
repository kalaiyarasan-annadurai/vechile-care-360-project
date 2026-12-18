package com.vehiclecare360.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupplierRepository extends JpaRepository<Supplier, UUID> {
    List<Supplier> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    Optional<Supplier> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
