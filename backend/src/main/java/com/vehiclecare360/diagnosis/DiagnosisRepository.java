package com.vehiclecare360.diagnosis;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DiagnosisRepository extends JpaRepository<Diagnosis, UUID> {
    List<Diagnosis> findByJobCardIdOrderByDiagnosedAtDesc(UUID jobCardId);
    Optional<Diagnosis> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
