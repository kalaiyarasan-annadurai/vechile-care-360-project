package com.vehiclecare360.reporting;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportingController {
    private final EntityManager em;

    public ReportingController(EntityManager em) {
        this.em = em;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<DashboardDto> dashboard() {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        boolean canSeeOps = TenantContext.hasPermission("REPORT_VIEW_OPS") || TenantContext.hasPermission("JOBCARD_READ");
        boolean canSeeFinancial = TenantContext.hasPermission("REPORT_VIEW_FINANCIAL");

        long todayJobCards = 0, vehiclesReceived = 0, inProgress = 0, awaitingApproval = 0, readyForDelivery = 0;
        if (canSeeOps) {
            todayJobCards = countQuery("SELECT COUNT(*) FROM job_cards WHERE organization_id=:o AND branch_id=:b AND arrival_at::date = CURRENT_DATE", orgId, branchId);
            vehiclesReceived = countQuery("SELECT COUNT(*) FROM job_cards WHERE organization_id=:o AND branch_id=:b AND status IN ('DRAFT','VEHICLE_RECEIVED','INSPECTION_PENDING')", orgId, branchId);
            inProgress = countQuery("SELECT COUNT(*) FROM job_cards WHERE organization_id=:o AND branch_id=:b AND status IN ('DIAGNOSIS_IN_PROGRESS','ESTIMATE_PENDING','WAITING_FOR_CUSTOMER_APPROVAL','APPROVED','REPAIR_IN_PROGRESS','WAITING_FOR_PARTS','QUALITY_CHECK')", orgId, branchId);
            awaitingApproval = countQuery("SELECT COUNT(*) FROM job_cards WHERE organization_id=:o AND branch_id=:b AND status IN ('ESTIMATE_PENDING','WAITING_FOR_CUSTOMER_APPROVAL')", orgId, branchId);
            readyForDelivery = countQuery("SELECT COUNT(*) FROM job_cards WHERE organization_id=:o AND branch_id=:b AND status = 'READY_FOR_DELIVERY'", orgId, branchId);
        }

        long todayWashes = countQuery("SELECT COUNT(*) FROM wash_bookings WHERE organization_id=:o AND branch_id=:b AND status IN ('COMPLETED','DELIVERED') AND COALESCE(completed_at, updated_at)::date = CURRENT_DATE", orgId, branchId);
        long lowStockAlerts = TenantContext.hasPermission("INVENTORY_READ")
                ? countQuery("SELECT COUNT(*) FROM inventory WHERE organization_id=:o AND branch_id=:b AND current_stock <= min_stock", orgId, branchId)
                : 0;
        long upcomingAppointments = TenantContext.hasPermission("APPOINTMENT_MANAGE")
                ? countQuery("SELECT COUNT(*) FROM appointments WHERE organization_id=:o AND branch_id=:b AND status IN ('SCHEDULED','CONFIRMED') AND scheduled_at >= NOW()", orgId, branchId)
                : 0;

        BigDecimal todayBilled = null, todayCollected = null, outstanding = null;
        if (canSeeFinancial) {
            todayBilled = sumQuery("SELECT COALESCE(SUM(grand_total),0) FROM invoices WHERE organization_id=:o AND branch_id=:b AND status <> 'CANCELLED' AND invoice_date = CURRENT_DATE", orgId, branchId);
            todayCollected = sumQuery("SELECT COALESCE(SUM(CASE WHEN payment_type='REFUND' THEN -amount ELSE amount END),0) FROM payments WHERE organization_id=:o AND branch_id=:b AND payment_date::date = CURRENT_DATE", orgId, branchId);
            outstanding = sumQuery("SELECT COALESCE(SUM(balance_due),0) FROM invoices WHERE organization_id=:o AND branch_id=:b AND status IN ('ISSUED','PARTIALLY_PAID')", orgId, branchId);
        }

        return ApiResponse.ok(new DashboardDto(
                todayJobCards, vehiclesReceived, inProgress, awaitingApproval, readyForDelivery,
                todayWashes, lowStockAlerts, upcomingAppointments,
                todayBilled, todayCollected, outstanding
        ));
    }

    @GetMapping("/revenue")
    @PreAuthorize("hasAuthority('REPORT_VIEW_FINANCIAL')")
    @SuppressWarnings("unchecked")
    public ApiResponse<RevenueReportDto> revenue(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean allBranches
    ) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        boolean orgWide = allBranches && TenantContext.isOwner();
        LocalDate start = from != null ? from : LocalDate.now().minusDays(30);
        LocalDate end = to != null ? to : LocalDate.now();

        String branchClause = orgWide ? "" : " AND branch_id = :b ";

        var billedQ = em.createNativeQuery("SELECT COALESCE(SUM(grand_total),0) FROM invoices WHERE organization_id=:o " + branchClause + " AND status <> 'CANCELLED' AND invoice_date BETWEEN :s AND :e")
                .setParameter("o", orgId).setParameter("s", start).setParameter("e", end);
        if (!orgWide) billedQ.setParameter("b", branchId);
        BigDecimal totalBilled = (BigDecimal) billedQ.getSingleResult();

        var collQ = em.createNativeQuery("SELECT COALESCE(SUM(CASE WHEN payment_type='REFUND' THEN -amount ELSE amount END),0) FROM payments WHERE organization_id=:o " + branchClause + " AND payment_date::date BETWEEN :s AND :e")
                .setParameter("o", orgId).setParameter("s", start).setParameter("e", end);
        if (!orgWide) collQ.setParameter("b", branchId);
        BigDecimal totalCollected = (BigDecimal) collQ.getSingleResult();

        var outQ = em.createNativeQuery("SELECT COALESCE(SUM(balance_due),0) FROM invoices WHERE organization_id=:o " + branchClause + " AND status IN ('ISSUED','PARTIALLY_PAID')")
                .setParameter("o", orgId);
        if (!orgWide) outQ.setParameter("b", branchId);
        BigDecimal totalOutstanding = (BigDecimal) outQ.getSingleResult();

        var expQ = em.createNativeQuery("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE organization_id=:o " + branchClause + " AND approval_status='APPROVED' AND expense_date BETWEEN :s AND :e")
                .setParameter("o", orgId).setParameter("s", start).setParameter("e", end);
        if (!orgWide) expQ.setParameter("b", branchId);
        BigDecimal totalExpenses = (BigDecimal) expQ.getSingleResult();

        BigDecimal estimatedOperatingCashNet = totalCollected.subtract(totalExpenses);

        String itemBranchClause = orgWide ? "" : " AND i.branch_id = :b ";
        var catQ = em.createNativeQuery("""
                        SELECT ii.item_type, COALESCE(SUM(ii.line_total),0)
                        FROM invoice_items ii
                        JOIN invoices i ON i.id = ii.invoice_id
                        WHERE i.organization_id=:o """ + itemBranchClause + """
                          AND i.status <> 'CANCELLED' AND i.invoice_date BETWEEN :s AND :e
                        GROUP BY ii.item_type
                        """)
                .setParameter("o", orgId).setParameter("s", start).setParameter("e", end);
        if (!orgWide) catQ.setParameter("b", branchId);
        List<NamedAmount> byCategory = ((List<Object[]>) catQ.getResultList()).stream()
                .map(r -> new NamedAmount((String) r[0], (BigDecimal) r[1])).toList();

        var pmQ = em.createNativeQuery("""
                        SELECT payment_method, COALESCE(SUM(CASE WHEN payment_type='REFUND' THEN -amount ELSE amount END),0)
                        FROM payments
                        WHERE organization_id=:o """ + branchClause + """
                          AND payment_date::date BETWEEN :s AND :e
                        GROUP BY payment_method
                        """)
                .setParameter("o", orgId).setParameter("s", start).setParameter("e", end);
        if (!orgWide) pmQ.setParameter("b", branchId);
        List<NamedAmount> byPaymentMethod = ((List<Object[]>) pmQ.getResultList()).stream()
                .map(r -> new NamedAmount((String) r[0], (BigDecimal) r[1])).toList();

        var dailyQ = em.createNativeQuery("""
                        SELECT invoice_date::text, COALESCE(SUM(grand_total),0), COALESCE(SUM(paid_amount),0)
                        FROM invoices
                        WHERE organization_id=:o """ + branchClause + """
                          AND status <> 'CANCELLED' AND invoice_date BETWEEN :s AND :e
                        GROUP BY invoice_date
                        ORDER BY invoice_date
                        """)
                .setParameter("o", orgId).setParameter("s", start).setParameter("e", end);
        if (!orgWide) dailyQ.setParameter("b", branchId);
        List<DailyRevenuePoint> dailySeries = ((List<Object[]>) dailyQ.getResultList()).stream()
                .map(r -> new DailyRevenuePoint((String) r[0], (BigDecimal) r[1], (BigDecimal) r[2])).toList();

        List<BranchPerformanceRow> branchComparison = List.of();
        if (TenantContext.isOwner()) {
            List<Object[]> brRows = em.createNativeQuery("""
                            SELECT b.id, b.name,
                                   COALESCE((SELECT COUNT(*) FROM job_cards jc WHERE jc.branch_id = b.id AND jc.arrival_at::date BETWEEN :s AND :e), 0),
                                   COALESCE((SELECT SUM(i.grand_total) FROM invoices i WHERE i.branch_id = b.id AND i.status <> 'CANCELLED' AND i.invoice_date BETWEEN :s AND :e), 0),
                                   COALESCE((SELECT SUM(CASE WHEN p.payment_type='REFUND' THEN -p.amount ELSE p.amount END) FROM payments p WHERE p.branch_id = b.id AND p.payment_date::date BETWEEN :s AND :e), 0)
                            FROM branches b
                            WHERE b.organization_id = :o
                            ORDER BY b.is_primary DESC, b.name
                            """)
                    .setParameter("o", orgId).setParameter("s", start).setParameter("e", end).getResultList();
            branchComparison = brRows.stream().map(r -> new BranchPerformanceRow(
                    (UUID) r[0], (String) r[1], ((Number) r[2]).longValue(), (BigDecimal) r[3], (BigDecimal) r[4]
            )).toList();
        }

        return ApiResponse.ok(new RevenueReportDto(
                start, end, totalBilled, totalCollected, totalOutstanding, totalExpenses,
                estimatedOperatingCashNet, byCategory, byPaymentMethod, dailySeries, branchComparison
        ));
    }

    @GetMapping("/service-performance")
    @PreAuthorize("hasAnyAuthority('REPORT_VIEW_OPS','REPORT_VIEW_FINANCIAL')")
    @SuppressWarnings("unchecked")
    public ApiResponse<ServicePerformanceDto> servicePerformance() {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();

        List<Object[]> mechRows = em.createNativeQuery("""
                        SELECT COALESCE(u.full_name, 'Unassigned'), COUNT(*),
                               SUM(CASE WHEN jc.status = 'DELIVERED' THEN 1 ELSE 0 END)
                        FROM job_cards jc
                        LEFT JOIN users u ON u.id = jc.assigned_mechanic_id
                        WHERE jc.organization_id=:o AND jc.branch_id=:b
                        GROUP BY u.full_name
                        ORDER BY COUNT(*) DESC
                        """)
                .setParameter("o", orgId).setParameter("b", branchId).getResultList();
        var mechanics = mechRows.stream().map(r -> new MechanicStat(
                (String) r[0], ((Number) r[1]).longValue(), ((Number) r[2]).longValue()
        )).toList();

        List<Object[]> popRows = em.createNativeQuery("""
                        SELECT description, COUNT(*)
                        FROM job_card_labour
                        WHERE organization_id=:o AND branch_id=:b
                        GROUP BY description
                        ORDER BY COUNT(*) DESC
                        LIMIT 10
                        """)
                .setParameter("o", orgId).setParameter("b", branchId).getResultList();
        var popularServices = popRows.stream().map(r -> new NamedCount((String) r[0], ((Number) r[1]).longValue())).toList();

        long repeatVehicles = ((Number) em.createNativeQuery("""
                        SELECT COUNT(*) FROM (
                            SELECT vehicle_id FROM job_cards WHERE organization_id=:o AND vehicle_id IS NOT NULL GROUP BY vehicle_id HAVING COUNT(*) > 1
                        ) t
                        """).setParameter("o", orgId).getSingleResult()).longValue();

        return ApiResponse.ok(new ServicePerformanceDto(mechanics, popularServices, repeatVehicles));
    }

    private long countQuery(String sql, UUID orgId, UUID branchId) {
        return ((Number) em.createNativeQuery(sql)
                .setParameter("o", orgId).setParameter("b", branchId).getSingleResult()).longValue();
    }

    private BigDecimal sumQuery(String sql, UUID orgId, UUID branchId) {
        return (BigDecimal) em.createNativeQuery(sql)
                .setParameter("o", orgId).setParameter("b", branchId).getSingleResult();
    }

    public record DashboardDto(
            long todayJobCards, long vehiclesReceived, long inProgress, long awaitingApproval, long readyForDelivery,
            long todayCompletedWashes, long lowStockAlerts, long upcomingAppointments,
            BigDecimal todayBilledRevenue, BigDecimal todayPaymentsCollected, BigDecimal outstandingBalances
    ) {}

    public record NamedAmount(String name, BigDecimal amount) {}
    public record DailyRevenuePoint(String date, BigDecimal billed, BigDecimal collected) {}
    public record BranchPerformanceRow(UUID branchId, String branchName, long jobCards, BigDecimal billedRevenue, BigDecimal collectedCash) {}
    public record RevenueReportDto(
            LocalDate from, LocalDate to,
            BigDecimal totalBilledRevenue, BigDecimal totalPaymentsCollected, BigDecimal totalOutstanding,
            BigDecimal totalApprovedExpenses, BigDecimal netCashAfterExpenses,
            List<NamedAmount> revenueByCategory, List<NamedAmount> paymentsByMethod,
            List<DailyRevenuePoint> dailySeries, List<BranchPerformanceRow> branchComparison
    ) {}
    public record MechanicStat(String mechanicName, long totalAssigned, long delivered) {}
    public record NamedCount(String name, long count) {}
    public record ServicePerformanceDto(List<MechanicStat> mechanicStats, List<NamedCount> popularServices, long repeatCustomerVehicles) {}
}
