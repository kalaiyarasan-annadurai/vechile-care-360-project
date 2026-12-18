package com.vehiclecare360.repair;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface RepairRecordRepository extends JpaRepository<RepairRecord, UUID> {
    List<RepairRecord> findByJobCardIdOrderByCreatedAtDesc(UUID jobCardId);
}
