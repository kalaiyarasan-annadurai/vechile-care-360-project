package com.vehiclecare360.expense;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/expenses")
public class ExpenseController {
    private final ExpenseRepository expenseRepo;
    private final AuditService auditService;

    public ExpenseController(ExpenseRepository expenseRepo, AuditService auditService) {
        this.expenseRepo = expenseRepo;
        this.auditService = auditService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('EXPENSE_READ')")
    public ApiResponse<List<Expense>> list() {
        return ApiResponse.ok(expenseRepo.findByOrganizationIdAndBranchIdOrderByExpenseDateDescCreatedAtDesc(
                TenantContext.getOrganizationId(), TenantContext.getBranchId()));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('EXPENSE_WRITE')")
    public ApiResponse<Expense> create(@Valid @RequestBody ExpenseRequest req) {
        Expense e = new Expense();
        e.setOrganizationId(TenantContext.getOrganizationId());
        e.setBranchId(TenantContext.getBranchId());
        e.setCategory(req.category().trim().toUpperCase());
        e.setAmount(req.amount());
        e.setExpenseDate(req.expenseDate() != null ? req.expenseDate() : LocalDate.now());
        e.setPaymentMode(req.paymentMode().trim().toUpperCase());
        e.setVendor(req.vendor());
        e.setNotes(req.notes());
        e.setReceiptAttachmentId(req.receiptAttachmentId());
        e.setApprovalStatus(TenantContext.isOwner() || TenantContext.get().roles().contains("MANAGER") ? "APPROVED" : "PENDING");
        e.setRecordedBy(TenantContext.getUserId());
        if ("APPROVED".equals(e.getApprovalStatus())) {
            e.setApprovedBy(TenantContext.getUserId());
        }
        e = expenseRepo.save(e);
        auditService.log("EXPENSE_RECORDED", "EXPENSE", e.getId().toString(),
                "Recorded expense " + e.getCategory() + " amount=" + e.getAmount());
        return ApiResponse.ok(e);
    }

    @PatchMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('EXPENSE_WRITE')")
    public ApiResponse<Expense> approve(@PathVariable UUID id, @RequestBody ApprovalReq req) {
        Expense e = expenseRepo.findByIdAndOrganizationId(id, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found"));
        e.setApprovalStatus(req.approved() ? "APPROVED" : "REJECTED");
        e.setApprovedBy(TenantContext.getUserId());
        return ApiResponse.ok(expenseRepo.save(e));
    }

    public record ExpenseRequest(
            @NotBlank String category,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            LocalDate expenseDate,
            @NotBlank String paymentMode,
            String vendor,
            String notes,
            UUID receiptAttachmentId
    ) {}
    public record ApprovalReq(boolean approved) {}
}
