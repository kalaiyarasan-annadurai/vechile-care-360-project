package com.vehiclecare360.billing;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EstimateRepository extends JpaRepository<Estimate, UUID> {
    List<Estimate> findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(UUID organizationId, UUID branchId);
    Optional<Estimate> findByIdAndOrganizationId(UUID id, UUID organizationId);
    long countByOrganizationId(UUID organizationId);
}
