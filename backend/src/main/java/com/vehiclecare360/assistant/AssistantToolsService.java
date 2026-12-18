package com.vehiclecare360.assistant;

import com.vehiclecare360.common.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

@Service
public class AssistantToolsService {

    private final EntityManager em;

    public AssistantToolsService(EntityManager em) {
        this.em = em;
    }

    public ToolExecutionResult executeTool(String toolName, Map<String, Object> args) {
        Map<String, Object> safeArgs = args != null ? args : Map.of();
        return switch (toolName) {
            case "get_dashboard_summary" -> getDashboardSummary();
            case "search_vehicle_history" -> searchVehicleHistory(str(safeArgs.get("query")));
            case "search_customers" -> searchCustomers(str(safeArgs.get("query")));
            case "search_job_cards" -> searchJobCards(str(safeArgs.get("query")), str(safeArgs.get("status")));
            case "get_job_card_detail" -> getJobCardDetail(str(safeArgs.get("jobCardNumber")));
            case "get_wash_queue" -> getWashQueue(str(safeArgs.get("status")));
            case "get_inventory_status" -> getInventoryStatus(str(safeArgs.get("query")), bool(safeArgs.get("lowStockOnly")));
            case "get_service_and_wash_catalog" -> getCatalog(str(safeArgs.get("query")));
            case "get_financial_and_invoices" -> getFinancialAndInvoices(str(safeArgs.get("query")), bool(safeArgs.get("outstandingOnly")));
            case "get_appointments" -> getAppointments(str(safeArgs.get("query")));
            default -> ToolExecutionResult.error("UNKNOWN_TOOL", "Unsupported tool: " + toolName);
        };
    }

    public ToolExecutionResult getDashboardSummary() {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        Map<String, Object> data = new LinkedHashMap<>();
        List<AssistantCard> cards = new ArrayList<>();

        boolean canSeeOps = TenantContext.hasPermission("REPORT_VIEW_OPS") || TenantContext.hasPermission("JOBCARD_READ");
        if (canSeeOps) {
            long todayJobs = countQuery("SELECT COUNT(*) FROM job_cards WHERE organization_id=:o AND branch_id=:b AND arrival_at::date = CURRENT_DATE", orgId, branchId);
            long inProgress = countQuery("SELECT COUNT(*) FROM job_cards WHERE organization_id=:o AND branch_id=:b AND status IN ('DIAGNOSIS_IN_PROGRESS','REPAIR_IN_PROGRESS','WAITING_FOR_PARTS','QUALITY_CHECK')", orgId, branchId);
            long awaitingApproval = countQuery("SELECT COUNT(*) FROM job_cards WHERE organization_id=:o AND branch_id=:b AND status IN ('ESTIMATE_PENDING','WAITING_FOR_CUSTOMER_APPROVAL')", orgId, branchId);
            long ready = countQuery("SELECT COUNT(*) FROM job_cards WHERE organization_id=:o AND branch_id=:b AND status = 'READY_FOR_DELIVERY'", orgId, branchId);
            data.put("todayJobCards", todayJobs);
            data.put("jobsInProgress", inProgress);
            data.put("awaitingCustomerApproval", awaitingApproval);
            data.put("readyForDelivery", ready);
            cards.add(new AssistantCard("KPI", "Today's Workshop Ops",
                    todayJobs + " today • " + inProgress + " active • " + ready + " ready for delivery",
                    "JOB_CARD", "/job-cards"));
        }

        if (TenantContext.hasPermission("WASH_READ") || TenantContext.hasPermission("REPORT_VIEW_OPS")) {
            long activeWashes = countQuery("SELECT COUNT(*) FROM wash_bookings WHERE organization_id=:o AND branch_id=:b AND status IN ('RECEIVED','IN_PROGRESS','QUALITY_CHECK')", orgId, branchId);
            long completedWashes = countQuery("SELECT COUNT(*) FROM wash_bookings WHERE organization_id=:o AND branch_id=:b AND status IN ('COMPLETED','DELIVERED') AND COALESCE(completed_at, updated_at)::date = CURRENT_DATE", orgId, branchId);
            data.put("activeWashQueue", activeWashes);
            data.put("todayCompletedWashes", completedWashes);
        }

        if (TenantContext.hasPermission("INVENTORY_READ")) {
            long lowStock = countQuery("SELECT COUNT(*) FROM inventory WHERE organization_id=:o AND branch_id=:b AND current_stock <= min_stock", orgId, branchId);
            data.put("lowStockAlerts", lowStock);
        }

        if (TenantContext.hasPermission("APPOINTMENT_MANAGE")) {
            long upcomingAppts = countQuery("SELECT COUNT(*) FROM appointments WHERE organization_id=:o AND branch_id=:b AND status IN ('SCHEDULED','CONFIRMED') AND scheduled_at >= NOW()", orgId, branchId);
            data.put("upcomingAppointments", upcomingAppts);
        }

        if (TenantContext.hasPermission("REPORT_VIEW_FINANCIAL")) {
            BigDecimal todayBilled = sumQuery("SELECT COALESCE(SUM(grand_total),0) FROM invoices WHERE organization_id=:o AND branch_id=:b AND status <> 'CANCELLED' AND invoice_date = CURRENT_DATE", orgId, branchId);
            BigDecimal todayCollected = sumQuery("SELECT COALESCE(SUM(CASE WHEN payment_type='REFUND' THEN -amount ELSE amount END),0) FROM payments WHERE organization_id=:o AND branch_id=:b AND payment_date::date = CURRENT_DATE", orgId, branchId);
            BigDecimal outstanding = sumQuery("SELECT COALESCE(SUM(balance_due),0) FROM invoices WHERE organization_id=:o AND branch_id=:b AND status IN ('ISSUED','PARTIALLY_PAID')", orgId, branchId);
            data.put("todayBilledRevenue", todayBilled);
            data.put("todayPaymentsCollected", todayCollected);
            data.put("totalOutstandingBalance", outstanding);
            cards.add(new AssistantCard("FINANCIAL", "Today's Billing & Cash",
                    "Billed: Rs " + todayBilled + " • Collected: Rs " + todayCollected + " • Due: Rs " + outstanding,
                    "INVOICE", "/invoices"));
        } else {
            data.put("financialMetricsRestricted", true);
        }

        return new ToolExecutionResult(true, data, cards);
    }

    @SuppressWarnings("unchecked")
    public ToolExecutionResult searchVehicleHistory(String query) {
        if (!TenantContext.hasPermission("VEHICLE_READ")) {
            return ToolExecutionResult.denied("You do not have permission (VEHICLE_READ) to view vehicle service history.");
        }
        UUID orgId = TenantContext.getOrganizationId();
        String q = query != null ? query.trim() : "";
        String normQ = q.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
        String likeQ = "%" + q.toLowerCase() + "%";
        String likeNorm = "%" + normQ + "%";

        List<Object[]> vehRows = em.createNativeQuery("""
                        SELECT v.id, COALESCE(v.registration_number, 'Unregistered'), COALESCE(vb.name,''), COALESCE(vm.name,''),
                               COALESCE(vc.name,''), COALESCE(c.full_name,''), COALESCE(c.primary_mobile,''),
                               v.current_odometer, COALESCE(v.fuel_type,''), COALESCE(v.colour,''), v.vin_number
                        FROM vehicles v
                        LEFT JOIN vehicle_categories vc ON vc.id = v.category_id
                        LEFT JOIN vehicle_brands vb ON vb.id = v.brand_id
                        LEFT JOIN vehicle_models vm ON vm.id = v.model_id
                        LEFT JOIN customers c ON c.id = v.customer_id
                        WHERE v.organization_id = :o
                          AND (:q = '' OR v.registration_number_normalized LIKE :normQ
                               OR LOWER(COALESCE(vb.name,'') || ' ' || COALESCE(vm.name,'')) LIKE :likeQ
                               OR COALESCE(c.primary_mobile,'') LIKE :likeQ
                               OR LOWER(COALESCE(c.full_name,'')) LIKE :likeQ)
                        ORDER BY v.updated_at DESC
                        LIMIT 5
                        """)
                .setParameter("o", orgId)
                .setParameter("q", q)
                .setParameter("normQ", likeNorm)
                .setParameter("likeQ", likeQ)
                .getResultList();

        boolean showSensitive = TenantContext.hasPermission("VEHICLE_SENSITIVE_VIEW");
        List<Map<String, Object>> vehicles = new ArrayList<>();
        List<AssistantCard> cards = new ArrayList<>();

        for (Object[] r : vehRows) {
            UUID vid = (UUID) r[0];
            String reg = (String) r[1];
            String title = ((String) r[2] + " " + (String) r[3]).trim();
            String owner = (String) r[5];
            String mobile = (String) r[6];
            int odo = r[7] != null ? ((Number) r[7]).intValue() : 0;

            List<Object[]> jcRows = em.createNativeQuery("""
                            SELECT jc.id, jc.job_card_number, jc.status, jc.odometer_reading, jc.arrival_at,
                                   (SELECT string_agg(jcc.complaint_text, '; ') FROM job_card_complaints jcc WHERE jcc.job_card_id = jc.id),
                                   (SELECT string_agg(d.title || ' [' || d.confidence_status || ']', '; ') FROM diagnoses d WHERE d.job_card_id = jc.id),
                                   (SELECT string_agg(rr.description, '; ') FROM repair_records rr WHERE rr.job_card_id = jc.id),
                                   (SELECT string_agg(jcp.part_name_snapshot || ' x' || jcp.quantity, ', ') FROM job_card_parts jcp WHERE jcp.job_card_id = jc.id)
                            FROM job_cards jc
                            WHERE jc.organization_id = :o AND jc.vehicle_id = :vid
                            ORDER BY jc.arrival_at DESC
                            LIMIT 5
                            """)
                    .setParameter("o", orgId)
                    .setParameter("vid", vid)
                    .getResultList();

            List<Map<String, Object>> visits = new ArrayList<>();
            for (Object[] j : jcRows) {
                Map<String, Object> visit = new LinkedHashMap<>();
                visit.put("jobCardNumber", j[1]);
                visit.put("status", j[2]);
                visit.put("odometer", j[3]);
                visit.put("arrivalAt", String.valueOf(j[4]));
                visit.put("complaints", j[5]);
                visit.put("diagnoses", j[6]);
                visit.put("repairs", j[7]);
                visit.put("partsReplaced", j[8]);
                visits.add(visit);
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("registrationNumber", reg);
            item.put("vehicle", title);
            item.put("category", r[4]);
            item.put("customerName", owner);
            item.put("customerMobile", mobile);
            item.put("currentOdometer", odo);
            item.put("fuelType", r[8]);
            item.put("colour", r[9]);
            if (showSensitive && r[10] != null) {
                item.put("vinNumber", r[10]);
            }
            item.put("recentVisits", visits);
            vehicles.add(item);

            String route = "/vehicles" + (reg != null && !reg.equals("Unregistered") ? "?q=" + reg : "");
            cards.add(new AssistantCard("VEHICLE", reg + " — " + title,
                    "Owner: " + owner + " (" + mobile + ") • " + odo + " km • " + visits.size() + " job visit(s)",
                    "VEHICLE", route));
        }

        // Also check job-card-only snapshots if no master vehicle matched
        if (vehicles.isEmpty() && !q.isBlank()) {
            List<Object[]> snapRows = em.createNativeQuery("""
                            SELECT jc.id, jc.job_card_number, COALESCE(jc.vehicle_registration_snapshot, 'Unregistered'),
                                   TRIM(COALESCE(jc.vehicle_brand_snapshot,'') || ' ' || COALESCE(jc.vehicle_model_snapshot,'')),
                                   COALESCE(jc.customer_name_snapshot,''), COALESCE(jc.customer_mobile_snapshot,''), jc.status
                            FROM job_cards jc
                            WHERE jc.organization_id = :o
                              AND (jc.vehicle_registration_normalized LIKE :normQ
                                   OR COALESCE(jc.customer_mobile_snapshot,'') LIKE :likeQ
                                   OR LOWER(COALESCE(jc.vehicle_brand_snapshot,'') || ' ' || COALESCE(jc.vehicle_model_snapshot,'')) LIKE :likeQ)
                            ORDER BY jc.arrival_at DESC
                            LIMIT 5
                            """)
                    .setParameter("o", orgId)
                    .setParameter("normQ", likeNorm)
                    .setParameter("likeQ", likeQ)
                    .getResultList();
            for (Object[] s : snapRows) {
                Map<String, Object> snap = new LinkedHashMap<>();
                snap.put("jobCardNumber", s[1]);
                snap.put("registrationNumber", s[2]);
                snap.put("vehicle", s[3]);
                snap.put("customerName", s[4]);
                snap.put("customerMobile", s[5]);
                snap.put("status", s[6]);
                snap.put("note", "Job-card-only record (not yet registered as master vehicle)");
                vehicles.add(snap);
                cards.add(new AssistantCard("JOB_CARD", s[1] + " • " + s[2],
                        s[3] + " • " + s[4] + " (" + s[5] + ") • " + s[6],
                        "JOB_CARD", "/job-cards/" + s[0]));
            }
        }

        return new ToolExecutionResult(true, Map.of("vehicles", vehicles, "count", vehicles.size()), cards);
    }

    @SuppressWarnings("unchecked")
    public ToolExecutionResult searchCustomers(String query) {
        if (!TenantContext.hasPermission("CUSTOMER_READ")) {
            return ToolExecutionResult.denied("You do not have permission (CUSTOMER_READ) to view customer details.");
        }
        UUID orgId = TenantContext.getOrganizationId();
        String likeQ = "%" + (query != null ? query.trim().toLowerCase() : "") + "%";
        boolean canSeeFinancial = TenantContext.hasPermission("INVOICE_READ") || TenantContext.hasPermission("REPORT_VIEW_FINANCIAL");

        List<Object[]> rows = em.createNativeQuery("""
                        SELECT c.id, c.full_name, c.primary_mobile, COALESCE(c.city,''), c.is_incomplete,
                               (SELECT COUNT(*) FROM vehicles v WHERE v.customer_id = c.id),
                               (SELECT COALESCE(SUM(i.balance_due),0) FROM invoices i WHERE i.customer_id = c.id AND i.status IN ('ISSUED','PARTIALLY_PAID'))
                        FROM customers c
                        WHERE c.organization_id = :o
                          AND (:q = '%%' OR LOWER(c.full_name) LIKE :q OR c.primary_mobile LIKE :q)
                        ORDER BY c.updated_at DESC
                        LIMIT 6
                        """)
                .setParameter("o", orgId)
                .setParameter("q", likeQ)
                .getResultList();

        List<Map<String, Object>> customers = new ArrayList<>();
        List<AssistantCard> cards = new ArrayList<>();
        for (Object[] r : rows) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("fullName", r[1]);
            c.put("mobile", r[2]);
            c.put("city", r[3]);
            c.put("incomplete", r[4]);
            c.put("vehicleCount", r[5]);
            if (canSeeFinancial) {
                c.put("outstandingBalance", r[6]);
            }
            customers.add(c);
            String sub = r[2] + " • " + r[5] + " vehicle(s)" + (canSeeFinancial ? " • Due: Rs " + r[6] : "");
            cards.add(new AssistantCard("CUSTOMER", (String) r[1], sub, "CUSTOMER", "/customers"));
        }
        return new ToolExecutionResult(true, Map.of("customers", customers), cards);
    }

    @SuppressWarnings("unchecked")
    public ToolExecutionResult searchJobCards(String query, String status) {
        if (!TenantContext.hasPermission("JOBCARD_READ")) {
            return ToolExecutionResult.denied("You do not have permission (JOBCARD_READ) to view job cards.");
        }
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        String likeQ = "%" + (query != null ? query.trim().toLowerCase() : "") + "%";
        String st = status != null ? status.trim().toUpperCase() : "";
        boolean canSeeMoney = TenantContext.hasPermission("ESTIMATE_MANAGE")
                || TenantContext.hasPermission("INVOICE_READ")
                || TenantContext.hasPermission("REPORT_VIEW_FINANCIAL");

        List<Object[]> rows = em.createNativeQuery("""
                        SELECT jc.id, jc.job_card_number, jc.status, jc.odometer_reading,
                               COALESCE(c.full_name, jc.customer_name_snapshot, ''),
                               COALESCE(c.primary_mobile, jc.customer_mobile_snapshot, ''),
                               COALESCE(v.registration_number, jc.vehicle_registration_snapshot, 'Unregistered'),
                               TRIM(COALESCE(vb.name, jc.vehicle_brand_snapshot, '') || ' ' || COALESCE(vm.name, jc.vehicle_model_snapshot, '')),
                               COALESCE(u.full_name, 'Unassigned'),
                               jc.estimate_amount, jc.arrival_at
                        FROM job_cards jc
                        LEFT JOIN customers c ON c.id = jc.customer_id
                        LEFT JOIN vehicles v ON v.id = jc.vehicle_id
                        LEFT JOIN vehicle_brands vb ON vb.id = v.brand_id
                        LEFT JOIN vehicle_models vm ON vm.id = v.model_id
                        LEFT JOIN users u ON u.id = jc.assigned_mechanic_id
                        WHERE jc.organization_id = :o AND jc.branch_id = :b
                          AND (:st = '' OR jc.status = :st)
                          AND (:q = '%%'
                               OR LOWER(jc.job_card_number) LIKE :q
                               OR LOWER(COALESCE(c.full_name, jc.customer_name_snapshot, '')) LIKE :q
                               OR COALESCE(c.primary_mobile, jc.customer_mobile_snapshot, '') LIKE :q
                               OR LOWER(COALESCE(v.registration_number, jc.vehicle_registration_snapshot, '')) LIKE :q)
                        ORDER BY jc.arrival_at DESC
                        LIMIT 8
                        """)
                .setParameter("o", orgId)
                .setParameter("b", branchId)
                .setParameter("st", st)
                .setParameter("q", likeQ)
                .getResultList();

        List<Map<String, Object>> list = new ArrayList<>();
        List<AssistantCard> cards = new ArrayList<>();
        for (Object[] r : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("jobCardNumber", r[1]);
            item.put("status", r[2]);
            item.put("odometer", r[3]);
            item.put("customerName", r[4]);
            item.put("customerMobile", r[5]);
            item.put("registrationNumber", r[6]);
            item.put("vehicle", r[7]);
            item.put("assignedMechanic", r[8]);
            if (canSeeMoney) {
                item.put("estimateAmount", r[9]);
            }
            item.put("arrivalAt", String.valueOf(r[10]));
            list.add(item);

            cards.add(new AssistantCard("JOB_CARD", r[1] + " (" + r[2] + ")",
                    r[6] + " " + r[7] + " • " + r[4] + " • Mech: " + r[8],
                    "JOB_CARD", "/job-cards/" + r[0]));
        }
        return new ToolExecutionResult(true, Map.of("jobCards", list, "count", list.size()), cards);
    }

    @SuppressWarnings("unchecked")
    public ToolExecutionResult getJobCardDetail(String jobCardNumber) {
        if (!TenantContext.hasPermission("JOBCARD_READ")) {
            return ToolExecutionResult.denied("You do not have permission (JOBCARD_READ) to view job card details.");
        }
        if (jobCardNumber == null || jobCardNumber.isBlank()) {
            return searchJobCards("", "");
        }
        UUID orgId = TenantContext.getOrganizationId();
        List<Object[]> rows = em.createNativeQuery("""
                        SELECT jc.id, jc.job_card_number, jc.status, jc.approval_status, jc.odometer_reading,
                               COALESCE(c.full_name, jc.customer_name_snapshot, ''),
                               COALESCE(c.primary_mobile, jc.customer_mobile_snapshot, ''),
                               COALESCE(v.registration_number, jc.vehicle_registration_snapshot, 'Unregistered'),
                               TRIM(COALESCE(vb.name, jc.vehicle_brand_snapshot, '') || ' ' || COALESCE(vm.name, jc.vehicle_model_snapshot, '')),
                               COALESCE(u.full_name, 'Unassigned'), jc.vehicle_condition, jc.existing_damage
                        FROM job_cards jc
                        LEFT JOIN customers c ON c.id = jc.customer_id
                        LEFT JOIN vehicles v ON v.id = jc.vehicle_id
                        LEFT JOIN vehicle_brands vb ON vb.id = v.brand_id
                        LEFT JOIN vehicle_models vm ON vm.id = v.model_id
                        LEFT JOIN users u ON u.id = jc.assigned_mechanic_id
                        WHERE jc.organization_id = :o AND LOWER(jc.job_card_number) = LOWER(:num)
                        LIMIT 1
                        """)
                .setParameter("o", orgId)
                .setParameter("num", jobCardNumber.trim())
                .getResultList();
        if (rows.isEmpty()) {
            return ToolExecutionResult.error("NOT_FOUND", "Job card not found: " + jobCardNumber);
        }
        Object[] r = rows.get(0);
        UUID jcid = (UUID) r[0];

        List<String> complaints = em.createNativeQuery("SELECT complaint_text FROM job_card_complaints WHERE job_card_id=:id ORDER BY created_at")
                .setParameter("id", jcid).getResultList();
        List<String> diagnoses = em.createNativeQuery("SELECT 'v' || version_number || ' [' || confidence_status || '] ' || title || ' - ' || COALESCE(details,'') FROM diagnoses WHERE job_card_id=:id ORDER BY version_number DESC")
                .setParameter("id", jcid).getResultList();
        List<String> repairs = em.createNativeQuery("SELECT description || COALESCE(' (QC: ' || quality_check_notes || ')', '') FROM repair_records WHERE job_card_id=:id ORDER BY created_at DESC")
                .setParameter("id", jcid).getResultList();
        List<String> parts = em.createNativeQuery("SELECT part_name_snapshot || ' x' || quantity FROM job_card_parts WHERE job_card_id=:id")
                .setParameter("id", jcid).getResultList();

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("jobCardNumber", r[1]);
        detail.put("status", r[2]);
        detail.put("approvalStatus", r[3]);
        detail.put("odometer", r[4]);
        detail.put("customerName", r[5]);
        detail.put("customerMobile", r[6]);
        detail.put("registrationNumber", r[7]);
        detail.put("vehicle", r[8]);
        detail.put("assignedMechanic", r[9]);
        detail.put("complaints", complaints);
        detail.put("diagnoses", diagnoses);
        detail.put("repairs", repairs);
        detail.put("partsIssued", parts);

        List<AssistantCard> cards = List.of(new AssistantCard(
                "JOB_CARD", r[1] + " • " + r[2],
                r[7] + " (" + r[8] + ") • " + r[5] + " • Mech: " + r[9],
                "JOB_CARD", "/job-cards/" + jcid
        ));
        return new ToolExecutionResult(true, detail, cards);
    }

    @SuppressWarnings("unchecked")
    public ToolExecutionResult getWashQueue(String status) {
        if (!TenantContext.hasPermission("WASH_READ")) {
            return ToolExecutionResult.denied("You do not have permission (WASH_READ) to view water wash bookings.");
        }
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        String st = status != null ? status.trim().toUpperCase() : "";

        List<Object[]> rows = em.createNativeQuery("""
                        SELECT wb.id, wb.token_number, wb.status, wb.vehicle_reg_snapshot,
                               ws.name, wb.total_amount, COALESCE(u.full_name, 'Unassigned'), wb.received_at
                        FROM wash_bookings wb
                        JOIN wash_services ws ON ws.id = wb.wash_service_id
                        LEFT JOIN users u ON u.id = wb.assigned_washer_id
                        WHERE wb.organization_id = :o AND wb.branch_id = :b
                          AND (:st = '' OR wb.status = :st)
                        ORDER BY wb.received_at DESC
                        LIMIT 8
                        """)
                .setParameter("o", orgId)
                .setParameter("b", branchId)
                .setParameter("st", st)
                .getResultList();

        List<Map<String, Object>> bookings = new ArrayList<>();
        List<AssistantCard> cards = new ArrayList<>();
        for (Object[] r : rows) {
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("tokenNumber", r[1]);
            b.put("status", r[2]);
            b.put("vehicleReg", r[3]);
            b.put("serviceName", r[4]);
            b.put("amount", r[5]);
            b.put("assignedWasher", r[6]);
            bookings.add(b);
            cards.add(new AssistantCard("WASH", r[1] + " (" + r[2] + ")",
                    r[3] + " • " + r[4] + " • Washer: " + r[6],
                    "WASH", "/wash"));
        }
        return new ToolExecutionResult(true, Map.of("washBookings", bookings, "count", bookings.size()), cards);
    }

    @SuppressWarnings("unchecked")
    public ToolExecutionResult getInventoryStatus(String query, boolean lowStockOnly) {
        if (!TenantContext.hasPermission("INVENTORY_READ")) {
            return ToolExecutionResult.denied("You do not have permission (INVENTORY_READ) to view spare parts inventory.");
        }
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        String likeQ = "%" + (query != null ? query.trim().toLowerCase() : "") + "%";

        List<Object[]> rows = em.createNativeQuery("""
                        SELECT sp.part_code, sp.name, COALESCE(sp.brand,''), inv.current_stock, inv.min_stock,
                               sp.selling_price, COALESCE(inv.bin_location,''), sp.unit_of_measure
                        FROM inventory inv
                        JOIN spare_parts sp ON sp.id = inv.spare_part_id
                        WHERE inv.organization_id = :o AND inv.branch_id = :b
                          AND (:lowOnly = false OR inv.current_stock <= inv.min_stock)
                          AND (:q = '%%' OR LOWER(sp.name) LIKE :q OR LOWER(sp.part_code) LIKE :q OR LOWER(COALESCE(sp.brand,'')) LIKE :q)
                        ORDER BY (inv.current_stock <= inv.min_stock) DESC, inv.current_stock ASC
                        LIMIT 10
                        """)
                .setParameter("o", orgId)
                .setParameter("b", branchId)
                .setParameter("lowOnly", lowStockOnly)
                .setParameter("q", likeQ)
                .getResultList();

        List<Map<String, Object>> parts = new ArrayList<>();
        List<AssistantCard> cards = new ArrayList<>();
        for (Object[] r : rows) {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("partCode", r[0]);
            p.put("name", r[1]);
            p.put("brand", r[2]);
            p.put("currentStock", r[3]);
            p.put("minStock", r[4]);
            p.put("sellingPrice", r[5]);
            p.put("binLocation", r[6]);
            p.put("unit", r[7]);
            parts.add(p);
            cards.add(new AssistantCard("INVENTORY", r[0] + " — " + r[1],
                    "Stock: " + r[3] + " " + r[7] + " (Min: " + r[4] + ") • Price: Rs " + r[5],
                    "INVENTORY", "/inventory"));
        }
        return new ToolExecutionResult(true, Map.of("parts", parts, "count", parts.size()), cards);
    }

    @SuppressWarnings("unchecked")
    public ToolExecutionResult getCatalog(String query) {
        UUID orgId = TenantContext.getOrganizationId();
        String likeQ = "%" + (query != null ? query.trim().toLowerCase() : "") + "%";

        List<Object[]> svcRows = em.createNativeQuery("""
                        SELECT s.service_code, s.name, s.labour_price, s.estimated_duration_minutes, COALESCE(sc.name,'')
                        FROM services s
                        LEFT JOIN service_categories sc ON sc.id = s.category_id
                        WHERE s.organization_id = :o AND s.active = true
                          AND (:q = '%%' OR LOWER(s.name) LIKE :q OR LOWER(s.service_code) LIKE :q)
                        ORDER BY s.name
                        LIMIT 10
                        """)
                .setParameter("o", orgId).setParameter("q", likeQ).getResultList();

        List<Object[]> washRows = em.createNativeQuery("""
                        SELECT ws.code, ws.name, ws.base_price, ws.estimated_minutes
                        FROM wash_services ws
                        WHERE ws.organization_id = :o AND ws.active = true
                          AND (:q = '%%' OR LOWER(ws.name) LIKE :q OR LOWER(ws.code) LIKE :q)
                        ORDER BY ws.name
                        LIMIT 10
                        """)
                .setParameter("o", orgId).setParameter("q", likeQ).getResultList();

        List<Map<String, Object>> services = svcRows.stream().map(r -> Map.<String, Object>of(
                "code", r[0], "name", r[1], "labourPrice", r[2], "estimatedMinutes", r[3], "category", r[4]
        )).toList();
        List<Map<String, Object>> washServices = washRows.stream().map(r -> Map.<String, Object>of(
                "code", r[0], "name", r[1], "basePrice", r[2], "estimatedMinutes", r[3]
        )).toList();

        return new ToolExecutionResult(true,
                Map.of("services", services, "washServices", washServices),
                List.of());
    }

    @SuppressWarnings("unchecked")
    public ToolExecutionResult getFinancialAndInvoices(String query, boolean outstandingOnly) {
        if (!TenantContext.hasPermission("INVOICE_READ") && !TenantContext.hasPermission("REPORT_VIEW_FINANCIAL")) {
            return ToolExecutionResult.denied("You do not have permission (INVOICE_READ / REPORT_VIEW_FINANCIAL) to view invoices or financial totals.");
        }
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        String likeQ = "%" + (query != null ? query.trim().toLowerCase() : "") + "%";

        List<Object[]> rows = em.createNativeQuery("""
                        SELECT i.invoice_number, i.status, i.invoice_date, i.grand_total, i.paid_amount, i.balance_due,
                               COALESCE(c.full_name, 'Walk-in'), COALESCE(v.registration_number, '')
                        FROM invoices i
                        LEFT JOIN customers c ON c.id = i.customer_id
                        LEFT JOIN vehicles v ON v.id = i.vehicle_id
                        WHERE i.organization_id = :o AND i.branch_id = :b
                          AND (:outOnly = false OR i.balance_due > 0)
                          AND (:q = '%%' OR LOWER(i.invoice_number) LIKE :q OR LOWER(COALESCE(c.full_name,'')) LIKE :q OR LOWER(COALESCE(v.registration_number,'')) LIKE :q)
                        ORDER BY i.created_at DESC
                        LIMIT 8
                        """)
                .setParameter("o", orgId)
                .setParameter("b", branchId)
                .setParameter("outOnly", outstandingOnly)
                .setParameter("q", likeQ)
                .getResultList();

        List<Map<String, Object>> invoices = new ArrayList<>();
        List<AssistantCard> cards = new ArrayList<>();
        for (Object[] r : rows) {
            Map<String, Object> inv = new LinkedHashMap<>();
            inv.put("invoiceNumber", r[0]);
            inv.put("status", r[1]);
            inv.put("invoiceDate", String.valueOf(r[2]));
            inv.put("grandTotal", r[3]);
            inv.put("paidAmount", r[4]);
            inv.put("balanceDue", r[5]);
            inv.put("customerName", r[6]);
            inv.put("vehicleReg", r[7]);
            invoices.add(inv);
            cards.add(new AssistantCard("INVOICE", r[0] + " (" + r[1] + ")",
                    r[6] + " • Total: Rs " + r[3] + " • Due: Rs " + r[5],
                    "INVOICE", "/invoices"));
        }
        return new ToolExecutionResult(true, Map.of("invoices", invoices, "count", invoices.size()), cards);
    }

    @SuppressWarnings("unchecked")
    public ToolExecutionResult getAppointments(String query) {
        if (!TenantContext.hasPermission("APPOINTMENT_MANAGE")) {
            return ToolExecutionResult.denied("You do not have permission (APPOINTMENT_MANAGE) to view appointments.");
        }
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        String likeQ = "%" + (query != null ? query.trim().toLowerCase() : "") + "%";

        List<Object[]> rows = em.createNativeQuery("""
                        SELECT a.scheduled_at, a.status, COALESCE(c.full_name,''), COALESCE(c.primary_mobile,''),
                               COALESCE(v.registration_number,''), COALESCE(s.name,''), COALESCE(a.notes,'')
                        FROM appointments a
                        JOIN customers c ON c.id = a.customer_id
                        JOIN vehicles v ON v.id = a.vehicle_id
                        LEFT JOIN services s ON s.id = a.service_id
                        WHERE a.organization_id = :o AND a.branch_id = :b
                          AND a.scheduled_at >= NOW() - INTERVAL '1 day'
                          AND (:q = '%%' OR LOWER(c.full_name) LIKE :q OR LOWER(COALESCE(v.registration_number,'')) LIKE :q)
                        ORDER BY a.scheduled_at ASC
                        LIMIT 8
                        """)
                .setParameter("o", orgId).setParameter("b", branchId).setParameter("q", likeQ).getResultList();

        List<Map<String, Object>> appts = rows.stream().map(r -> Map.<String, Object>of(
                "scheduledAt", String.valueOf(r[0]), "status", r[1], "customerName", r[2],
                "mobile", r[3], "vehicleReg", r[4], "service", r[5], "notes", r[6]
        )).toList();

        List<AssistantCard> cards = appts.isEmpty() ? List.of() : List.of(
                new AssistantCard("APPOINTMENT", appts.size() + " Upcoming Appointment(s)",
                        appts.get(0).get("vehicleReg") + " • " + appts.get(0).get("customerName"),
                        "APPOINTMENT", "/appointments")
        );
        return new ToolExecutionResult(true, Map.of("appointments", appts), cards);
    }

    private long countQuery(String sql, UUID orgId, UUID branchId) {
        return ((Number) em.createNativeQuery(sql)
                .setParameter("o", orgId).setParameter("b", branchId).getSingleResult()).longValue();
    }

    private BigDecimal sumQuery(String sql, UUID orgId, UUID branchId) {
        return (BigDecimal) em.createNativeQuery(sql)
                .setParameter("o", orgId).setParameter("b", branchId).getSingleResult();
    }

    private String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private boolean bool(Object v) {
        return v instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(v));
    }

    public record AssistantCard(String type, String title, String subtitle, String module, String route) {}

    public record ToolExecutionResult(boolean allowed, Map<String, Object> data, List<AssistantCard> cards) {
        public static ToolExecutionResult denied(String reason) {
            return new ToolExecutionResult(false, Map.of("status", "ACCESS_DENIED", "message", reason), List.of());
        }

        public static ToolExecutionResult error(String code, String reason) {
            return new ToolExecutionResult(false, Map.of("status", code, "message", reason), List.of());
        }
    }
}
