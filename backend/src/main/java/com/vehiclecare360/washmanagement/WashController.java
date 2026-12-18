package com.vehiclecare360.washmanagement;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.BusinessException;
import com.vehiclecare360.common.exception.ConflictException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.customer.Customer;
import com.vehiclecare360.customer.CustomerRepository;
import com.vehiclecare360.identity.User;
import com.vehiclecare360.identity.UserRepository;
import com.vehiclecare360.servicecatalog.TaxConfiguration;
import com.vehiclecare360.servicecatalog.TaxConfigurationRepository;
import com.vehiclecare360.vehicle.Vehicle;
import com.vehiclecare360.vehicle.VehicleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class WashController {
    private static final Set<String> VALID_WASH_STATUSES = Set.of(
            "RECEIVED", "IN_PROGRESS", "QUALITY_CHECK", "COMPLETED", "DELIVERED", "CANCELLED"
    );

    private final WashServiceItemRepository washServiceRepo;
    private final WashBookingRepository washBookingRepo;
    private final TaxConfigurationRepository taxRepo;
    private final CustomerRepository customerRepo;
    private final VehicleRepository vehicleRepo;
    private final UserRepository userRepo;
    private final AuditService auditService;

    public WashController(
            WashServiceItemRepository washServiceRepo,
            WashBookingRepository washBookingRepo,
            TaxConfigurationRepository taxRepo,
            CustomerRepository customerRepo,
            VehicleRepository vehicleRepo,
            UserRepository userRepo,
            AuditService auditService
    ) {
        this.washServiceRepo = washServiceRepo;
        this.washBookingRepo = washBookingRepo;
        this.taxRepo = taxRepo;
        this.customerRepo = customerRepo;
        this.vehicleRepo = vehicleRepo;
        this.userRepo = userRepo;
        this.auditService = auditService;
    }

    @GetMapping("/wash-services")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<WashServiceDto>> listServices() {
        UUID orgId = TenantContext.getOrganizationId();
        return ApiResponse.ok(washServiceRepo.findByOrganizationIdOrderByNameAsc(orgId).stream()
                .map(s -> toServiceDto(s, orgId)).toList());
    }

    @PostMapping("/wash-services")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    public ApiResponse<WashServiceDto> createService(@Valid @RequestBody WashServiceRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        String code = req.code().trim().toUpperCase();
        if (washServiceRepo.findByOrganizationIdAndCode(orgId, code).isPresent()) {
            throw new ConflictException("Wash service code already exists");
        }
        WashServiceItem ws = new WashServiceItem();
        ws.setOrganizationId(orgId);
        applyWashService(ws, req, code);
        ws = washServiceRepo.save(ws);
        return ApiResponse.ok(toServiceDto(ws, orgId));
    }

    @PutMapping("/wash-services/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    public ApiResponse<WashServiceDto> updateService(@PathVariable UUID id, @Valid @RequestBody WashServiceRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        WashServiceItem ws = washServiceRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Wash service not found"));
        applyWashService(ws, req, req.code().trim().toUpperCase());
        ws = washServiceRepo.save(ws);
        return ApiResponse.ok(toServiceDto(ws, orgId));
    }

    @GetMapping("/wash-bookings")
    @PreAuthorize("hasAuthority('WASH_READ')")
    public ApiResponse<List<WashBookingDto>> listBookings(@RequestParam(required = false) String status) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        var list = washBookingRepo.findByOrganizationIdAndBranchIdOrderByReceivedAtDesc(orgId, branchId);
        if (status != null && !status.isBlank()) {
            String target = status.trim().toUpperCase();
            list = list.stream().filter(w -> w.getStatus().equals(target)).toList();
        }
        return ApiResponse.ok(list.stream().map(this::toBookingDto).toList());
    }

    @PostMapping("/wash-bookings")
    @PreAuthorize("hasAuthority('WASH_MANAGE')")
    @Transactional
    public ApiResponse<WashBookingDto> createBooking(@Valid @RequestBody CreateWashRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();

        WashServiceItem ws = washServiceRepo.findByIdAndOrganizationId(req.washServiceId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Wash service not found"));

        Customer customer = req.customerId() != null
                ? customerRepo.findByIdAndOrganizationId(req.customerId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"))
                : null;
        Vehicle vehicle = req.vehicleId() != null
                ? vehicleRepo.findByIdAndOrganizationId(req.vehicleId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"))
                : null;

        String regNo = vehicle != null ? vehicle.getRegistrationNumber() : req.vehicleRegistrationNumber();
        if (regNo == null || regNo.isBlank()) {
            throw new BusinessException("REG_REQUIRED", "Vehicle registration number is required");
        }

        BigDecimal taxRate = ws.getTaxConfigId() != null
                ? taxRepo.findByIdAndOrganizationId(ws.getTaxConfigId(), orgId).map(TaxConfiguration::getTotalRate).orElse(BigDecimal.valueOf(18))
                : BigDecimal.valueOf(18);
        BigDecimal price = ws.getBasePrice();
        BigDecimal total = price.multiply(BigDecimal.ONE.add(taxRate.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)))
                .setScale(2, RoundingMode.HALF_UP);

        long seq = washBookingRepo.countByOrganizationIdAndBranchId(orgId, branchId) + 1;
        String token = String.format("W-%03d", seq);

        WashBooking wb = new WashBooking();
        wb.setOrganizationId(orgId);
        wb.setBranchId(branchId);
        wb.setCustomerId(customer != null ? customer.getId() : (vehicle != null ? vehicle.getCustomerId() : null));
        wb.setVehicleId(vehicle != null ? vehicle.getId() : null);
        wb.setWashServiceId(ws.getId());
        wb.setTokenNumber(token);
        wb.setBookingType(req.bookingType() != null ? req.bookingType().toUpperCase() : "WALK_IN");
        wb.setCustomerNameSnapshot(customer != null ? customer.getFullName() : req.customerName());
        wb.setCustomerMobileSnapshot(customer != null ? customer.getPrimaryMobile() : req.customerMobile());
        wb.setVehicleRegSnapshot(regNo.trim().toUpperCase());
        wb.setVehicleTypeSnapshot(req.vehicleType());
        wb.setAssignedWasherId(req.assignedWasherId());
        wb.setPrice(price);
        wb.setTaxRate(taxRate);
        wb.setTotalAmount(total);
        wb.setNotes(req.notes());
        wb = washBookingRepo.save(wb);

        auditService.log("WASH_CREATED", "WASH_BOOKING", wb.getId().toString(),
                "Created wash token " + token + " for " + wb.getVehicleRegSnapshot());
        return ApiResponse.ok(toBookingDto(wb));
    }

    @PatchMapping("/wash-bookings/{id}/assign")
    @PreAuthorize("hasAuthority('WASH_MANAGE')")
    public ApiResponse<WashBookingDto> assignWasher(@PathVariable UUID id, @Valid @RequestBody AssignWasherRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        WashBooking wb = washBookingRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Wash booking not found"));
        userRepo.findByIdAndOrganizationId(req.washerId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Washer not found"));
        wb.setAssignedWasherId(req.washerId());
        return ApiResponse.ok(toBookingDto(washBookingRepo.save(wb)));
    }

    @PatchMapping("/wash-bookings/{id}/status")
    @PreAuthorize("hasAuthority('WASH_MANAGE')")
    public ApiResponse<WashBookingDto> updateStatus(@PathVariable UUID id, @Valid @RequestBody WashStatusRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        WashBooking wb = washBookingRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Wash booking not found"));
        String next = req.status().trim().toUpperCase();
        if (!VALID_WASH_STATUSES.contains(next)) {
            throw new BusinessException("INVALID_WASH_STATUS", "Invalid wash status: " + next);
        }
        wb.setStatus(next);
        if ("COMPLETED".equals(next)) wb.setCompletedAt(Instant.now());
        if ("DELIVERED".equals(next)) wb.setDeliveredAt(Instant.now());
        if (req.notes() != null && !req.notes().isBlank()) {
            wb.setNotes(req.notes());
        }
        wb = washBookingRepo.save(wb);
        auditService.log("WASH_STATUS_CHANGED", "WASH_BOOKING", wb.getId().toString(),
                "Wash " + wb.getTokenNumber() + " -> " + next);
        return ApiResponse.ok(toBookingDto(wb));
    }

    private void applyWashService(WashServiceItem ws, WashServiceRequest req, String code) {
        ws.setCode(code);
        ws.setName(req.name().trim());
        ws.setDescription(req.description());
        ws.setVehicleCategoryId(req.vehicleCategoryId());
        ws.setTaxConfigId(req.taxConfigId());
        ws.setBasePrice(req.basePrice());
        if (req.estimatedMinutes() != null) ws.setEstimatedMinutes(req.estimatedMinutes());
        if (req.active() != null) ws.setActive(req.active());
    }

    private WashServiceDto toServiceDto(WashServiceItem ws, UUID orgId) {
        BigDecimal taxRate = ws.getTaxConfigId() != null
                ? taxRepo.findByIdAndOrganizationId(ws.getTaxConfigId(), orgId).map(TaxConfiguration::getTotalRate).orElse(BigDecimal.valueOf(18))
                : BigDecimal.valueOf(18);
        return new WashServiceDto(ws.getId(), ws.getCode(), ws.getName(), ws.getDescription(),
                ws.getVehicleCategoryId(), ws.getTaxConfigId(), taxRate, ws.getBasePrice(), ws.getEstimatedMinutes(), ws.isActive());
    }

    private WashBookingDto toBookingDto(WashBooking wb) {
        String serviceName = washServiceRepo.findById(wb.getWashServiceId()).map(WashServiceItem::getName).orElse("");
        String washerName = wb.getAssignedWasherId() != null
                ? userRepo.findById(wb.getAssignedWasherId()).map(User::getFullName).orElse("")
                : "";
        boolean showMoney = TenantContext.hasPermission("INVOICE_READ") || TenantContext.hasPermission("REPORT_VIEW_FINANCIAL")
                || TenantContext.hasPermission("WASH_MANAGE") && !TenantContext.get().roles().equals(Set.of("WASHER"));
        return new WashBookingDto(
                wb.getId(), wb.getTokenNumber(), wb.getBookingType(), wb.getCustomerId(),
                wb.getCustomerNameSnapshot(), wb.getCustomerMobileSnapshot(),
                wb.getVehicleId(), wb.getVehicleRegSnapshot(), wb.getVehicleTypeSnapshot(),
                wb.getWashServiceId(), serviceName, wb.getAssignedWasherId(), washerName,
                wb.getStatus(), showMoney ? wb.getPrice() : null, showMoney ? wb.getTaxRate() : null,
                showMoney ? wb.getTotalAmount() : null, wb.getNotes(), wb.getInvoiceId(),
                wb.getReceivedAt(), wb.getCompletedAt(), wb.getDeliveredAt()
        );
    }

    public record WashServiceRequest(
            @NotBlank String code, @NotBlank String name, String description,
            UUID vehicleCategoryId, UUID taxConfigId,
            @NotNull @DecimalMin("0.00") BigDecimal basePrice,
            @Min(5) Integer estimatedMinutes, Boolean active
    ) {}
    public record WashServiceDto(
            UUID id, String code, String name, String description, UUID vehicleCategoryId,
            UUID taxConfigId, BigDecimal taxRate, BigDecimal basePrice, int estimatedMinutes, boolean active
    ) {}
    public record CreateWashRequest(
            @NotNull UUID washServiceId, UUID customerId, UUID vehicleId,
            String customerName, String customerMobile, String vehicleRegistrationNumber,
            String vehicleType, String bookingType, UUID assignedWasherId, String notes
    ) {}
    public record AssignWasherRequest(@NotNull UUID washerId) {}
    public record WashStatusRequest(@NotBlank String status, String notes) {}
    public record WashBookingDto(
            UUID id, String tokenNumber, String bookingType, UUID customerId,
            String customerName, String customerMobile, UUID vehicleId,
            String vehicleRegistrationNumber, String vehicleType, UUID washServiceId,
            String washServiceName, UUID assignedWasherId, String assignedWasherName,
            String status, BigDecimal price, BigDecimal taxRate, BigDecimal totalAmount,
            String notes, UUID invoiceId, Instant receivedAt, Instant completedAt, Instant deliveredAt
    ) {}
}
