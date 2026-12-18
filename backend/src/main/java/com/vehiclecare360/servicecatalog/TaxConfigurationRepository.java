package com.vehiclecare360.servicecatalog;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaxConfigurationRepository extends JpaRepository<TaxConfiguration, UUID> {
    List<TaxConfiguration> findByOrganizationIdOrderByTotalRateAsc(UUID organizationId);
    Optional<TaxConfiguration> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<TaxConfiguration> findByOrganizationIdAndCode(UUID organizationId, String code);
}
