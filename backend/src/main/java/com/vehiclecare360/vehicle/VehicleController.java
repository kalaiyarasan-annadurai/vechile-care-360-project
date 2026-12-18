package com.vehiclecare360.vehicle;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.api.PageResponse;
import com.vehiclecare360.common.exception.ConflictException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.customer.Customer;
import com.vehiclecare360.customer.CustomerRepository;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {
    private final VehicleRepository vehicleRepository;
    private final CustomerRepository customerRepository;
    private final VehicleCategoryRepository categoryRepo;
    private final VehicleBrandRepository brandRepo;
    private final VehicleModelRepository modelRepo;
    private final AuditService auditService;
    private final EntityManager entityManager;

    public VehicleController(
            VehicleRepository vehicleRepository,
            CustomerRepository customerRepository,
            VehicleCategoryRepository categoryRepo,
            VehicleBrandRepository brandRepo,
            VehicleModelRepository modelRepo,
            AuditService auditService,
            EntityManager entityManager
    ) {
        this.vehicleRepository = vehicleRepository;
        this.customerRepository = customerRepository;
        this.categoryRepo = categoryRepo;
        this.brandRepo = brandRepo;
        this.modelRepo = modelRepo;
        this.auditService = auditService;
        this.entityManager = entityManager;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('VEHICLE_READ')")
    public ApiResponse<PageResponse<VehicleDto>> list(
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return search(query, page, size);
    }

    @GetMapping("/search")
    @PreAuthorize("hasAuthority('VEHICLE_READ')")
    public ApiResponse<PageResponse<VehicleDto>> search(
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        UUID orgId = TenantContext.getOrganizationId();
        String raw = query != null ? query.trim() : "";
        String norm = Vehicle.normalizeRegNo(raw);
        var result = vehicleRepository.searchByRegOrCustomer(orgId, raw, norm, PageRequest.of(page, Math.min(size, 100)));
        return ApiResponse.ok(PageResponse.from(result, this::toDto));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('VEHICLE_WRITE')")
    @Transactional
    public ApiResponse<VehicleDto> create(@Valid @RequestBody VehicleRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        if (req.customerId() != null) {
            customerRepository.findByIdAndOrganizationId(req.customerId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
        }
        categoryRepo.findByIdAndOrganizationId(req.categoryId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle category not found"));
        brandRepo.findByIdAndOrganizationId(req.brandId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle brand not found"));
        if (req.modelId() != null) {
            modelRepo.findByIdAndOrganizationId(req.modelId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle model not found"));
        }

        String norm = Vehicle.normalizeRegNo(req.registrationNumber());
        if (!norm.isBlank() && vehicleRepository.existsByOrganizationIdAndRegistrationNumberNormalized(orgId, norm)) {
            throw new ConflictException("Vehicle with registration number " + req.registrationNumber() + " already exists");
        }

        Vehicle v = new Vehicle();
        v.setOrganizationId(orgId);
        applyFields(v, req, norm.isBlank() ? null : norm);
        v = vehicleRepository.save(v);
        auditService.log("VEHICLE_CREATED", "VEHICLE", v.getId().toString(),
                "Registered vehicle " + (v.getRegistrationNumber() != null ? v.getRegistrationNumber() : "(Unregistered)"));
        return ApiResponse.ok(toDto(v));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('VEHICLE_READ')")
    public ApiResponse<VehicleDto> get(@PathVariable UUID id) {
        Vehicle v = vehicleRepository.findByIdAndOrganizationId(id, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        return ApiResponse.ok(toDto(v));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('VEHICLE_WRITE')")
    @Transactional
    public ApiResponse<VehicleDto> update(@PathVariable UUID id, @Valid @RequestBody VehicleRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        Vehicle v = vehicleRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        if (req.customerId() != null) {
            customerRepository.findByIdAndOrganizationId(req.customerId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
        }
        if (req.modelId() != null) {
            modelRepo.findByIdAndOrganizationId(req.modelId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle model not found"));
        }
        String norm = Vehicle.normalizeRegNo(req.registrationNumber());
        if (!norm.isBlank()) {
            vehicleRepository.findByOrganizationIdAndRegistrationNumberNormalized(orgId, norm)
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> {
                        throw new ConflictException("Another vehicle already uses registration number " + req.registrationNumber());
                    });
        }
        applyFields(v, req, norm.isBlank() ? null : norm);
        v = vehicleRepository.save(v);
        auditService.log("VEHICLE_UPDATED", "VEHICLE", v.getId().toString(),
                "Updated vehicle " + (v.getRegistrationNumber() != null ? v.getRegistrationNumber() : v.getId()));
        return ApiResponse.ok(toDto(v));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('VEHICLE_READ')")
    @SuppressWarnings("unchecked")
    public ApiResponse<VehicleHistoryDto> history(@PathVariable UUID id) {
        UUID orgId = TenantContext.getOrganizationId();
        Vehicle v = vehicleRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        VehicleDto vehicleDto = toDto(v);
        boolean canSeeFinancial = TenantContext.hasPermission("INVOICE_READ")
                || TenantContext.hasPermission("REPORT_VIEW_FINANCIAL")
                || TenantContext.hasPermission("ESTIMATE_MANAGE");

        List<Object[]> jcRows = entityManager.createNativeQuery("""
                        SELECT jc.id, jc.job_card_number, jc.arrival_at, jc.odometer_reading, jc.status,
                               jc.delivered_at, COALESCE(u.full_name, ''), b.name
                        FROM job_cards jc
                        LEFT JOIN users u ON u.id = jc.assigned_mechanic_id
                        JOIN branches b ON b.id = jc.branch_id
                        WHERE jc.organization_id = :orgId AND jc.vehicle_id = :vid
                        ORDER BY jc.arrival_at DESC
                        """)
                .setParameter("orgId", orgId).setParameter("vid", id).getResultList();

        List<JobVisitHistory> visits = new ArrayList<>();
        for (Object[] r : jcRows) {
            UUID jcId = (UUID) r[0];
            List<String> complaints = entityManager.createNativeQuery(
                            "SELECT complaint_text FROM job_card_complaints WHERE job_card_id = :jcId ORDER BY created_at")
                    .setParameter("jcId", jcId).getResultList();

            List<Object[]> diagRows = entityManager.createNativeQuery(
                            "SELECT title, details, confidence_status, version_number, diagnosed_at FROM diagnoses WHERE job_card_id = :jcId ORDER BY diagnosed_at DESC")
                    .setParameter("jcId", jcId).getResultList();
            var diagnoses = diagRows.stream().map(d -> new DiagnosisHistoryItem(
                    (String) d[0], (String) d[1], (String) d[2], ((Number) d[3]).intValue(), d[4].toString()
            )).toList();

            List<Object[]> repairRows = entityManager.createNativeQuery(
                            "SELECT description, quality_check_notes, warranty_info, completed_at FROM repair_records WHERE job_card_id = :jcId ORDER BY created_at DESC")
                    .setParameter("jcId", jcId).getResultList();
            var repairs = repairRows.stream().map(rep -> new RepairHistoryItem(
                    (String) rep[0], (String) rep[1], (String) rep[2], rep[3] != null ? rep[3].toString() : null
            )).toList();

            List<Object[]> partRows = entityManager.createNativeQuery(
                            "SELECT part_name_snapshot, quantity, unit_price, total_amount FROM job_card_parts WHERE job_card_id = :jcId ORDER BY issued_at")
                    .setParameter("jcId", jcId).getResultList();
            var parts = partRows.stream().map(p -> new PartHistoryItem(
                    (String) p[0], (BigDecimal) p[1],
                    canSeeFinancial ? (BigDecimal) p[2] : null,
                    canSeeFinancial ? (BigDecimal) p[3] : null
            )).toList();

            List<InvoiceHistoryItem> invoices = List.of();
            if (canSeeFinancial) {
                List<Object[]> invRows = entityManager.createNativeQuery(
                                "SELECT id, invoice_number, invoice_date, grand_total, paid_amount, balance_due, status FROM invoices WHERE job_card_id = :jcId ORDER BY created_at DESC")
                        .setParameter("jcId", jcId).getResultList();
                invoices = invRows.stream().map(inv -> new InvoiceHistoryItem(
                        (UUID) inv[0], (String) inv[1], inv[2].toString(),
                        (BigDecimal) inv[3], (BigDecimal) inv[4], (BigDecimal) inv[5], (String) inv[6]
                )).toList();
            }

            visits.add(new JobVisitHistory(
                    jcId, (String) r[1], r[2].toString(), ((Number) r[3]).intValue(),
                    (String) r[4], r[5] != null ? r[5].toString() : null,
                    (String) r[6], (String) r[7], complaints, diagnoses, repairs, parts, invoices
            ));
        }

        List<Object[]> washRows = entityManager.createNativeQuery("""
                        SELECT wb.id, wb.token_number, ws.name, wb.status, wb.received_at, wb.completed_at, wb.total_amount
                        FROM wash_bookings wb
                        JOIN wash_services ws ON ws.id = wb.wash_service_id
                        WHERE wb.organization_id = :orgId AND wb.vehicle_id = :vid
                        ORDER BY wb.received_at DESC
                        """)
                .setParameter("orgId", orgId).setParameter("vid", id).getResultList();

        var washes = washRows.stream().map(w -> new WashHistoryItem(
                (UUID) w[0], (String) w[1], (String) w[2], (String) w[3],
                w[4].toString(), w[5] != null ? w[5].toString() : null,
                canSeeFinancial ? (BigDecimal) w[6] : null
        )).toList();

        List<OdometerPoint> odometerTimeline = visits.stream()
                .map(jv -> new OdometerPoint(jv.arrivalAt(), jv.odometerReading(), jv.jobCardNumber()))
                .toList();

        return ApiResponse.ok(new VehicleHistoryDto(vehicleDto, odometerTimeline, visits, washes));
    }

    private void applyFields(Vehicle v, VehicleRequest req, String norm) {
        v.setCustomerId(req.customerId());
        v.setCategoryId(req.categoryId());
        v.setBrandId(req.brandId());
        v.setModelId(req.modelId());
        v.setRegistrationNumber(req.registrationNumber() != null && !req.registrationNumber().isBlank()
                ? req.registrationNumber().trim().toUpperCase() : null);
        v.setRegistrationNumberNormalized(norm);
        v.setVariant(req.variant());
        v.setManufacturingYear(req.manufacturingYear());
        v.setFuelType(req.fuelType());
        v.setColour(req.colour());
        v.setVinNumber(req.vinNumber());
        v.setEngineNumber(req.engineNumber());
        if (req.currentOdometer() != null) {
            v.setCurrentOdometer(req.currentOdometer());
        }
        v.setNotes(req.notes());
        boolean hasCoreDetails = v.getCustomerId() != null && v.getModelId() != null && v.getRegistrationNumber() != null;
        v.setIncomplete(req.incomplete() != null ? req.incomplete() : !hasCoreDetails);
    }

    private VehicleDto toDto(Vehicle v) {
        Customer cust = v.getCustomerId() != null ? customerRepository.findById(v.getCustomerId()).orElse(null) : null;
        String catName = categoryRepo.findById(v.getCategoryId()).map(VehicleCategory::getName).orElse("");
        String brandName = brandRepo.findById(v.getBrandId()).map(VehicleBrand::getName).orElse("");
        String modelName = v.getModelId() != null ? modelRepo.findById(v.getModelId()).map(VehicleModel::getName).orElse("") : "";
        boolean canViewSensitive = TenantContext.hasPermission("VEHICLE_SENSITIVE_VIEW");
        return new VehicleDto(
                v.getId(), v.getCustomerId(),
                cust != null ? cust.getFullName() : "",
                cust != null ? cust.getPrimaryMobile() : "",
                v.getCategoryId(), catName,
                v.getBrandId(), brandName,
                v.getModelId(), modelName,
                v.getRegistrationNumber(), v.getRegistrationNumberNormalized(),
                v.getVariant(), v.getManufacturingYear(), v.getFuelType(), v.getColour(),
                canViewSensitive ? v.getVinNumber() : maskSensitive(v.getVinNumber()),
                canViewSensitive ? v.getEngineNumber() : maskSensitive(v.getEngineNumber()),
                v.getCurrentOdometer(), v.getNotes(), v.isIncomplete(), v.getCreatedAt()
        );
    }

    private String maskSensitive(String value) {
        if (value == null || value.isBlank()) return null;
        if (value.length() <= 4) return "****";
        return "*".repeat(value.length() - 4) + value.substring(value.length() - 4);
    }

    public record VehicleRequest(
            UUID customerId,
            @NotNull UUID categoryId,
            @NotNull UUID brandId,
            UUID modelId,
            String registrationNumber,
            String variant,
            Integer manufacturingYear,
            String fuelType,
            String colour,
            String vinNumber,
            String engineNumber,
            @Min(0) Integer currentOdometer,
            String notes,
            Boolean incomplete
    ) {}

    public record VehicleDto(
            UUID id, UUID customerId, String customerName, String customerMobile,
            UUID categoryId, String categoryName,
            UUID brandId, String brandName,
            UUID modelId, String modelName,
            String registrationNumber, String registrationNumberNormalized,
            String variant, Integer manufacturingYear, String fuelType, String colour,
            String vinNumber, String engineNumber, int currentOdometer, String notes, boolean incomplete, Instant createdAt
    ) {}

    public record OdometerPoint(String date, int odometer, String jobCardNumber) {}
    public record DiagnosisHistoryItem(String title, String details, String confidenceStatus, int versionNumber, String diagnosedAt) {}
    public record RepairHistoryItem(String description, String qualityCheckNotes, String warrantyInfo, String completedAt) {}
    public record PartHistoryItem(String partName, BigDecimal quantity, BigDecimal unitPrice, BigDecimal totalAmount) {}
    public record InvoiceHistoryItem(UUID id, String invoiceNumber, String invoiceDate, BigDecimal grandTotal, BigDecimal paidAmount, BigDecimal balanceDue, String status) {}
    public record WashHistoryItem(UUID id, String tokenNumber, String serviceName, String status, String receivedAt, String completedAt, BigDecimal totalAmount) {}
    public record JobVisitHistory(
            UUID id, String jobCardNumber, String arrivalAt, int odometerReading, String status,
            String deliveredAt, String mechanicName, String branchName,
            List<String> complaints, List<DiagnosisHistoryItem> diagnoses,
            List<RepairHistoryItem> repairs, List<PartHistoryItem> partsReplaced,
            List<InvoiceHistoryItem> invoices
    ) {}
    public record VehicleHistoryDto(
            VehicleDto vehicle,
            List<OdometerPoint> odometerTimeline,
            List<JobVisitHistory> jobVisits,
            List<WashHistoryItem> washVisits
    ) {}
}
