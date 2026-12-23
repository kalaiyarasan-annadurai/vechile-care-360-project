package com.vehiclecare360.customer;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.api.PageResponse;
import com.vehiclecare360.common.exception.ConflictException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {
    private final CustomerRepository customerRepository;
    private final CustomerConsentRepository consentRepository;
    private final AuditService auditService;
    private final EntityManager entityManager;

    public CustomerController(
            CustomerRepository customerRepository,
            CustomerConsentRepository consentRepository,
            AuditService auditService,
            EntityManager entityManager
    ) {
        this.customerRepository = customerRepository;
        this.consentRepository = consentRepository;
        this.auditService = auditService;
        this.entityManager = entityManager;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CUSTOMER_READ')")
    public ApiResponse<PageResponse<CustomerDto>> list(
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        UUID orgId = TenantContext.getOrganizationId();
        var result = customerRepository.search(orgId, query != null ? query.trim() : "", PageRequest.of(page, Math.min(size, 100)));
        return ApiResponse.ok(PageResponse.from(result, c -> toDto(c, orgId)));
    }

    @GetMapping("/check-duplicate")
    @PreAuthorize("hasAuthority('CUSTOMER_READ')")
    public ApiResponse<Map<String, Object>> checkDuplicate(@RequestParam String mobile) {
        UUID orgId = TenantContext.getOrganizationId();
        String normalized = normalizeMobile(mobile);
        if (normalized == null) {
            return ApiResponse.ok(Map.of("exists", false));
        }
        var existing = customerRepository.findByOrganizationIdAndPrimaryMobile(orgId, normalized);
        if (existing.isPresent()) {
            return ApiResponse.ok(Map.of("exists", true, "customer", toDto(existing.get(), orgId)));
        }
        return ApiResponse.ok(Map.of("exists", false));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CUSTOMER_WRITE')")
    @Transactional
    public ApiResponse<CustomerDto> create(@Valid @RequestBody CustomerRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        String mobile = normalizeMobile(req.primaryMobile());
        if (mobile != null && customerRepository.existsByOrganizationIdAndPrimaryMobile(orgId, mobile)) {
            throw new ConflictException("A customer with mobile number " + mobile + " already exists");
        }
        Customer c = new Customer();
        c.setOrganizationId(orgId);
        c.setPrimaryBranchId(TenantContext.getBranchId());
        applyFields(c, req, mobile);
        c = customerRepository.save(c);
        saveConsents(orgId, c.getId(), req);
        auditService.log("CUSTOMER_CREATED", "CUSTOMER", c.getId().toString(),
                "Registered customer " + c.getFullName() + " (" + c.getPrimaryMobile() + ")");
        return ApiResponse.ok(toDto(c, orgId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CUSTOMER_READ')")
    public ApiResponse<CustomerProfileDto> get(@PathVariable UUID id) {
        UUID orgId = TenantContext.getOrganizationId();
        Customer c = customerRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
        return ApiResponse.ok(buildProfile(c, orgId));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CUSTOMER_WRITE')")
    @Transactional
    public ApiResponse<CustomerDto> update(@PathVariable UUID id, @Valid @RequestBody CustomerRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        Customer c = customerRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
        String mobile = normalizeMobile(req.primaryMobile());
        if (mobile != null) {
            customerRepository.findByOrganizationIdAndPrimaryMobile(orgId, mobile)
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> {
                        throw new ConflictException("Another customer already uses mobile number " + mobile);
                    });
        }
        applyFields(c, req, mobile);
        if (req.status() != null && !req.status().isBlank()) {
            c.setStatus(req.status().toUpperCase());
        }
        c = customerRepository.save(c);
        saveConsents(orgId, c.getId(), req);
        auditService.log("CUSTOMER_UPDATED", "CUSTOMER", c.getId().toString(),
                "Updated customer " + c.getFullName());
        return ApiResponse.ok(toDto(c, orgId));
    }

    private void applyFields(Customer c, CustomerRequest req, String mobile) {
        c.setFullName(req.fullName().trim());
        c.setPrimaryMobile(mobile);
        c.setAltMobile(req.altMobile() != null && !req.altMobile().isBlank() ? normalizeMobile(req.altMobile()) : null);
        c.setEmail(req.email() != null && !req.email().isBlank() ? req.email().trim() : null);
        c.setAddress(req.address() != null && !req.address().isBlank() ? req.address().trim() : null);
        c.setCity(req.city() != null && !req.city().isBlank() ? req.city().trim() : null);
        c.setState(req.state() != null && !req.state().isBlank() ? req.state().trim() : null);
        c.setStateCode(req.stateCode());
        c.setPostalCode(req.postalCode() != null && !req.postalCode().isBlank() ? req.postalCode().trim() : null);
        c.setNotes(req.notes() != null && !req.notes().isBlank() ? req.notes().trim() : null);
        c.setPreferredLanguage("ta".equalsIgnoreCase(req.preferredLanguage()) ? "ta" : "en");
        boolean hasDetails = c.getEmail() != null || c.getAddress() != null || c.getCity() != null;
        c.setIncomplete(req.incomplete() != null ? req.incomplete() : !hasDetails);
    }

    private void saveConsents(UUID orgId, UUID customerId, CustomerRequest req) {
        upsertConsent(orgId, customerId, "SERVICE_UPDATES", req.serviceConsent() == null || req.serviceConsent());
        upsertConsent(orgId, customerId, "PROMOTIONAL", Boolean.TRUE.equals(req.promoConsent()));
        upsertConsent(orgId, customerId, "WHATSAPP", Boolean.TRUE.equals(req.whatsappConsent()));
    }

    private void upsertConsent(UUID orgId, UUID customerId, String type, boolean granted) {
        CustomerConsent cc = consentRepository.findByCustomerIdAndConsentType(customerId, type)
                .orElseGet(() -> {
                    CustomerConsent n = new CustomerConsent();
                    n.setOrganizationId(orgId);
                    n.setCustomerId(customerId);
                    n.setConsentType(type);
                    n.setSource("STAFF_UI");
                    return n;
                });
        cc.setGranted(granted);
        if (granted) {
            cc.setGrantedAt(Instant.now());
            cc.setRevokedAt(null);
        } else {
            cc.setRevokedAt(Instant.now());
        }
        consentRepository.save(cc);
    }

    private String normalizeMobile(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String cleaned = raw.replaceAll("[^0-9+]", "");
        return cleaned.isBlank() ? null : cleaned;
    }

    private CustomerDto toDto(Customer c, UUID orgId) {
        long vehicleCount = ((Number) entityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM vehicles WHERE organization_id = :orgId AND customer_id = :cid")
                .setParameter("orgId", orgId).setParameter("cid", c.getId()).getSingleResult()).longValue();
        BigDecimal outstanding = (BigDecimal) entityManager.createNativeQuery(
                        "SELECT COALESCE(SUM(balance_due), 0) FROM invoices WHERE organization_id = :orgId AND customer_id = :cid AND status IN ('ISSUED','PARTIALLY_PAID')")
                .setParameter("orgId", orgId).setParameter("cid", c.getId()).getSingleResult();
        return new CustomerDto(
                c.getId(), c.getFullName(), c.getPrimaryMobile(), c.getAltMobile(), c.getEmail(),
                c.getAddress(), c.getCity(), c.getState(), c.getStateCode(), c.getPostalCode(),
                c.getNotes(), c.getPreferredLanguage(), c.getStatus(), c.isIncomplete(),
                vehicleCount, outstanding, c.getCreatedAt()
        );
    }

    @SuppressWarnings("unchecked")
    private CustomerProfileDto buildProfile(Customer c, UUID orgId) {
        CustomerDto base = toDto(c, orgId);
        Map<String, Boolean> consents = consentRepository.findByOrganizationIdAndCustomerId(orgId, c.getId()).stream()
                .collect(Collectors.toMap(CustomerConsent::getConsentType, CustomerConsent::isGranted, (a, b) -> b));

        List<Object[]> vehicleRows = entityManager.createNativeQuery("""
                        SELECT v.id, COALESCE(v.registration_number, 'Unregistered'), vb.name, COALESCE(vm.name, ''), vc.name, v.current_odometer
                        FROM vehicles v
                        JOIN vehicle_brands vb ON vb.id = v.brand_id
                        LEFT JOIN vehicle_models vm ON vm.id = v.model_id
                        JOIN vehicle_categories vc ON vc.id = v.category_id
                        WHERE v.organization_id = :orgId AND v.customer_id = :cid
                        ORDER BY v.created_at DESC
                        """)
                .setParameter("orgId", orgId).setParameter("cid", c.getId()).getResultList();

        var vehicles = vehicleRows.stream().map(r -> new CustomerVehicleSummary(
                (UUID) r[0], (String) r[1], (String) r[2], (String) r[3], (String) r[4], ((Number) r[5]).intValue()
        )).toList();

        List<Object[]> invoiceRows = entityManager.createNativeQuery("""
                        SELECT i.id, i.invoice_number, i.invoice_date, i.grand_total, i.paid_amount, i.balance_due, i.status
                        FROM invoices i
                        WHERE i.organization_id = :orgId AND i.customer_id = :cid
                        ORDER BY i.created_at DESC
                        LIMIT 25
                        """)
                .setParameter("orgId", orgId).setParameter("cid", c.getId()).getResultList();

        var invoices = invoiceRows.stream().map(r -> new CustomerInvoiceSummary(
                (UUID) r[0], (String) r[1], r[2].toString(),
                (BigDecimal) r[3], (BigDecimal) r[4], (BigDecimal) r[5], (String) r[6]
        )).toList();

        List<Object[]> visitRows = entityManager.createNativeQuery("""
                        SELECT jc.id, jc.job_card_number, COALESCE(v.registration_number, jc.vehicle_registration_snapshot, 'Unregistered'), jc.status, jc.arrival_at, jc.odometer_reading
                        FROM job_cards jc
                        LEFT JOIN vehicles v ON v.id = jc.vehicle_id
                        WHERE jc.organization_id = :orgId AND jc.customer_id = :cid
                        ORDER BY jc.arrival_at DESC
                        LIMIT 25
                        """)
                .setParameter("orgId", orgId).setParameter("cid", c.getId()).getResultList();

        var visits = visitRows.stream().map(r -> new CustomerVisitSummary(
                (UUID) r[0], (String) r[1], (String) r[2], (String) r[3], r[4].toString(), ((Number) r[5]).intValue()
        )).toList();

        return new CustomerProfileDto(base, consents, vehicles, invoices, visits);
    }

    public record CustomerRequest(
            @NotBlank String fullName,
            @Pattern(regexp = "^$|^[0-9+\\-\\s]{8,18}$", message = "Invalid mobile number") String primaryMobile,
            String altMobile,
            String email,
            String address,
            String city,
            String state,
            String stateCode,
            String postalCode,
            String notes,
            String preferredLanguage,
            String status,
            Boolean serviceConsent,
            Boolean promoConsent,
            Boolean whatsappConsent,
            Boolean incomplete
    ) {}

    public record CustomerDto(
            UUID id, String fullName, String primaryMobile, String altMobile, String email,
            String address, String city, String state, String stateCode, String postalCode,
            String notes, String preferredLanguage, String status, boolean incomplete,
            long vehicleCount, BigDecimal outstandingBalance, Instant createdAt
    ) {}

    public record CustomerVehicleSummary(UUID id, String registrationNumber, String brand, String model, String category, int currentOdometer) {}
    public record CustomerInvoiceSummary(UUID id, String invoiceNumber, String invoiceDate, BigDecimal grandTotal, BigDecimal paidAmount, BigDecimal balanceDue, String status) {}
    public record CustomerVisitSummary(UUID id, String jobCardNumber, String registrationNumber, String status, String arrivalAt, int odometerReading) {}

    public record CustomerProfileDto(
            CustomerDto customer,
            Map<String, Boolean> consents,
            List<CustomerVehicleSummary> vehicles,
            List<CustomerInvoiceSummary> invoices,
            List<CustomerVisitSummary> visitHistory
    ) {}
}
