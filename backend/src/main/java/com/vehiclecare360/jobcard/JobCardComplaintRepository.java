package com.vehiclecare360.jobcard;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface JobCardComplaintRepository extends JpaRepository<JobCardComplaint, UUID> {
    List<JobCardComplaint> findByJobCardIdOrderByCreatedAtAsc(UUID jobCardId);
}
