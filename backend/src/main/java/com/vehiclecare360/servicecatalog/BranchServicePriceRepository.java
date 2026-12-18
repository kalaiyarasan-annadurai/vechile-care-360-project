package com.vehiclecare360.servicecatalog;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface BranchServicePriceRepository extends JpaRepository<BranchServicePrice, UUID> {
    Optional<BranchServicePrice> findByBranchIdAndServiceId(UUID branchId, UUID serviceId);
}
