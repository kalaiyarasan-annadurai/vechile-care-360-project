package com.vehiclecare360.customer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    Optional<Customer> findByIdAndOrganizationId(UUID id, UUID organizationId);
    boolean existsByOrganizationIdAndPrimaryMobile(UUID organizationId, String primaryMobile);
    Optional<Customer> findByOrganizationIdAndPrimaryMobile(UUID organizationId, String primaryMobile);

    @Query("""
            SELECT c FROM Customer c
            WHERE c.organizationId = :orgId
              AND (:q IS NULL OR :q = '' OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR c.primaryMobile LIKE CONCAT('%', :q, '%')
                   OR COALESCE(c.altMobile, '') LIKE CONCAT('%', :q, '%'))
            ORDER BY c.createdAt DESC
            """)
    Page<Customer> search(@Param("orgId") UUID orgId, @Param("q") String query, Pageable pageable);
}
