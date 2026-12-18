package com.vehiclecare360.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, UUID> {
    List<InventoryItem> findByOrganizationIdAndBranchId(UUID organizationId, UUID branchId);
    Optional<InventoryItem> findByBranchIdAndSparePartId(UUID branchId, UUID sparePartId);
}
