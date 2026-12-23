package com.vehiclecare360.jobcard;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface JobCardRepository extends JpaRepository<JobCard, UUID> {
    Optional<JobCard> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<JobCard> findByOrganizationIdAndIdempotencyKey(UUID organizationId, String idempotencyKey);
    long countByOrganizationId(UUID organizationId);

    @Query(value = """
            SELECT jc.* FROM job_cards jc
            LEFT JOIN customers c ON c.id = jc.customer_id
            LEFT JOIN vehicles v ON v.id = jc.vehicle_id
            WHERE jc.organization_id = :orgId
              AND jc.branch_id = :branchId
              AND (:status IS NULL OR :status = '' OR jc.status = :status)
              AND (:stateGroup IS NULL OR :stateGroup = ''
                   OR (:stateGroup = 'ACTIVE' AND jc.status NOT IN ('DELIVERED', 'CANCELLED'))
                   OR (:stateGroup = 'COMPLETED' AND jc.status IN ('DELIVERED', 'CANCELLED')))
              AND (:mechanicId IS NULL OR jc.assigned_mechanic_id = :mechanicId)
              AND (:q = '' OR LOWER(jc.job_card_number) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR (:normQ <> '' AND (COALESCE(v.registration_number_normalized, '') LIKE CONCAT('%', :normQ, '%')
                                         OR COALESCE(jc.vehicle_registration_normalized, '') LIKE CONCAT('%', :normQ, '%')))
                   OR COALESCE(c.primary_mobile, '') LIKE CONCAT('%', :q, '%')
                   OR COALESCE(jc.customer_mobile_snapshot, '') LIKE CONCAT('%', :q, '%')
                   OR LOWER(COALESCE(c.full_name, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(jc.customer_name_snapshot, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(jc.vehicle_brand_snapshot, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(jc.vehicle_model_snapshot, '')) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY jc.arrival_at DESC
            """,
            countQuery = """
            SELECT COUNT(*) FROM job_cards jc
            LEFT JOIN customers c ON c.id = jc.customer_id
            LEFT JOIN vehicles v ON v.id = jc.vehicle_id
            WHERE jc.organization_id = :orgId
              AND jc.branch_id = :branchId
              AND (:status IS NULL OR :status = '' OR jc.status = :status)
              AND (:stateGroup IS NULL OR :stateGroup = ''
                   OR (:stateGroup = 'ACTIVE' AND jc.status NOT IN ('DELIVERED', 'CANCELLED'))
                   OR (:stateGroup = 'COMPLETED' AND jc.status IN ('DELIVERED', 'CANCELLED')))
              AND (:mechanicId IS NULL OR jc.assigned_mechanic_id = :mechanicId)
              AND (:q = '' OR LOWER(jc.job_card_number) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR (:normQ <> '' AND (COALESCE(v.registration_number_normalized, '') LIKE CONCAT('%', :normQ, '%')
                                         OR COALESCE(jc.vehicle_registration_normalized, '') LIKE CONCAT('%', :normQ, '%')))
                   OR COALESCE(c.primary_mobile, '') LIKE CONCAT('%', :q, '%')
                   OR COALESCE(jc.customer_mobile_snapshot, '') LIKE CONCAT('%', :q, '%')
                   OR LOWER(COALESCE(c.full_name, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(jc.customer_name_snapshot, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(jc.vehicle_brand_snapshot, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(jc.vehicle_model_snapshot, '')) LIKE LOWER(CONCAT('%', :q, '%')))
            """,
            nativeQuery = true)
    Page<JobCard> searchBranchJobs(
            @Param("orgId") UUID orgId,
            @Param("branchId") UUID branchId,
            @Param("status") String status,
            @Param("stateGroup") String stateGroup,
            @Param("mechanicId") UUID mechanicId,
            @Param("q") String q,
            @Param("normQ") String normQ,
            Pageable pageable
    );
}
