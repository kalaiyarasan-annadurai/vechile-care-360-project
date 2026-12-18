package com.vehiclecare360.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SparePartRepository extends JpaRepository<SparePart, UUID> {
    List<SparePart> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    Optional<SparePart> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<SparePart> findByOrganizationIdAndPartCode(UUID organizationId, String partCode);
}
