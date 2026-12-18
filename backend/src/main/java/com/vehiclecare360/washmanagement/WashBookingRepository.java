package com.vehiclecare360.washmanagement;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WashBookingRepository extends JpaRepository<WashBooking, UUID> {
    List<WashBooking> findByOrganizationIdAndBranchIdOrderByReceivedAtDesc(UUID organizationId, UUID branchId);
    Optional<WashBooking> findByIdAndOrganizationId(UUID id, UUID organizationId);
    long countByOrganizationIdAndBranchId(UUID organizationId, UUID branchId);
}
