package com.vehiclecare360.repair;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface JobCardLabourRepository extends JpaRepository<JobCardLabour, UUID> {
    List<JobCardLabour> findByJobCardIdOrderByCreatedAtAsc(UUID jobCardId);
}
