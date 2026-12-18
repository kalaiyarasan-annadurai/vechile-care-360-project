package com.vehiclecare360.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    List<Payment> findByInvoiceIdOrderByPaymentDateDesc(UUID invoiceId);
    Optional<Payment> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<Payment> findByOrganizationIdAndIdempotencyKey(UUID organizationId, String idempotencyKey);
    long countByOrganizationId(UUID organizationId);
}
