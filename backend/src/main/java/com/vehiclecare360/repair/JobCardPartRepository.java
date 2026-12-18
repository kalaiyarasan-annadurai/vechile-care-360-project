package com.vehiclecare360.repair;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface JobCardPartRepository extends JpaRepository<JobCardPart, UUID> {
    List<JobCardPart> findByJobCardIdOrderByIssuedAtAsc(UUID jobCardId);
}
