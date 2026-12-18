package com.vehiclecare360.appointment;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {
    List<Appointment> findByOrganizationIdAndBranchIdOrderByScheduledAtAsc(UUID organizationId, UUID branchId);
    Optional<Appointment> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
