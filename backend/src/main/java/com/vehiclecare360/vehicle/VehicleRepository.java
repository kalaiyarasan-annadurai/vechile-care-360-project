package com.vehiclecare360.vehicle;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {
    Optional<Vehicle> findByIdAndOrganizationId(UUID id, UUID organizationId);
    List<Vehicle> findByOrganizationIdAndCustomerIdOrderByCreatedAtDesc(UUID organizationId, UUID customerId);
    boolean existsByOrganizationIdAndRegistrationNumberNormalized(UUID organizationId, String normalized);
    Optional<Vehicle> findByOrganizationIdAndRegistrationNumberNormalized(UUID organizationId, String normalized);

    @Query(value = """
            SELECT v.* FROM vehicles v
            LEFT JOIN customers c ON c.id = v.customer_id
            JOIN vehicle_brands vb ON vb.id = v.brand_id
            LEFT JOIN vehicle_models vm ON vm.id = v.model_id
            WHERE v.organization_id = :orgId
              AND (:q = ''
                   OR (:normQ <> '' AND COALESCE(v.registration_number_normalized, '') LIKE CONCAT('%', :normQ, '%'))
                   OR COALESCE(c.primary_mobile, '') LIKE CONCAT('%', :q, '%')
                   OR LOWER(COALESCE(c.full_name, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(vb.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(vm.name, '')) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY v.updated_at DESC
            """,
            countQuery = """
            SELECT COUNT(*) FROM vehicles v
            LEFT JOIN customers c ON c.id = v.customer_id
            JOIN vehicle_brands vb ON vb.id = v.brand_id
            LEFT JOIN vehicle_models vm ON vm.id = v.model_id
            WHERE v.organization_id = :orgId
              AND (:q = ''
                   OR (:normQ <> '' AND COALESCE(v.registration_number_normalized, '') LIKE CONCAT('%', :normQ, '%'))
                   OR COALESCE(c.primary_mobile, '') LIKE CONCAT('%', :q, '%')
                   OR LOWER(COALESCE(c.full_name, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(vb.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(vm.name, '')) LIKE LOWER(CONCAT('%', :q, '%')))
            """,
            nativeQuery = true)
    Page<Vehicle> searchByRegOrCustomer(
            @Param("orgId") UUID orgId,
            @Param("q") String rawQuery,
            @Param("normQ") String normalizedQuery,
            Pageable pageable
    );
}
