package com.vehiclecare360.billing;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface CreditNoteRepository extends JpaRepository<CreditNote, UUID> {
    List<CreditNote> findByInvoiceIdOrderByIssuedAtDesc(UUID invoiceId);
    long countByOrganizationId(UUID organizationId);
}
