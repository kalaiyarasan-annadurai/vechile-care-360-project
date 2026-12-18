package com.vehiclecare360.expense;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {
    List<Expense> findByOrganizationIdAndBranchIdOrderByExpenseDateDescCreatedAtDesc(UUID organizationId, UUID branchId);
    Optional<Expense> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
