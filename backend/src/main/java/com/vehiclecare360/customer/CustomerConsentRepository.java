package com.vehiclecare360.customer;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerConsentRepository extends JpaRepository<CustomerConsent, UUID> {
    List<CustomerConsent> findByOrganizationIdAndCustomerId(UUID organizationId, UUID customerId);
    Optional<CustomerConsent> findByCustomerIdAndConsentType(UUID customerId, String consentType);
}
