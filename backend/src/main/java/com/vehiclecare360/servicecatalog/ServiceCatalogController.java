package com.vehiclecare360.servicecatalog;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.ConflictException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ServiceCatalogController {
    private final TaxConfigurationRepository taxRepo;
    private final ServiceCategoryRepository categoryRepo;
    private final ServiceItemRepository serviceRepo;
    private final BranchServicePriceRepository branchPriceRepo;

    public ServiceCatalogController(
            TaxConfigurationRepository taxRepo,
            ServiceCategoryRepository categoryRepo,
            ServiceItemRepository serviceRepo,
            BranchServicePriceRepository branchPriceRepo
    ) {
        this.taxRepo = taxRepo;
        this.categoryRepo = categoryRepo;
        this.serviceRepo = serviceRepo;
        this.branchPriceRepo = branchPriceRepo;
    }

    @GetMapping("/taxes")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<TaxConfiguration>> listTaxes() {
        return ApiResponse.ok(taxRepo.findByOrganizationIdOrderByTotalRateAsc(TenantContext.getOrganizationId()));
    }

    @PostMapping("/taxes")
    @PreAuthorize("hasAnyAuthority('CATALOG_MANAGE','ORG_MANAGE')")
    public ApiResponse<TaxConfiguration> createTax(@Valid @RequestBody TaxRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        String code = req.code().trim().toUpperCase();
        if (taxRepo.findByOrganizationIdAndCode(orgId, code).isPresent()) {
            throw new ConflictException("Tax code already exists");
        }
        TaxConfiguration t = new TaxConfiguration();
        t.setOrganizationId(orgId);
        applyTax(t, req, code);
        return ApiResponse.ok(taxRepo.save(t));
    }

    @PutMapping("/taxes/{id}")
    @PreAuthorize("hasAnyAuthority('CATALOG_MANAGE','ORG_MANAGE')")
    public ApiResponse<TaxConfiguration> updateTax(@PathVariable UUID id, @Valid @RequestBody TaxRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        TaxConfiguration t = taxRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Tax configuration not found"));
        applyTax(t, req, req.code().trim().toUpperCase());
        return ApiResponse.ok(taxRepo.save(t));
    }

    @GetMapping("/service-categories")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ServiceCategory>> listCategories() {
        return ApiResponse.ok(categoryRepo.findByOrganizationIdOrderByNameAsc(TenantContext.getOrganizationId()));
    }

    @PostMapping("/service-categories")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    public ApiResponse<ServiceCategory> createCategory(@Valid @RequestBody CategoryRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        String code = req.code().trim().toUpperCase();
        if (categoryRepo.findByOrganizationIdAndCode(orgId, code).isPresent()) {
            throw new ConflictException("Service category code already exists");
        }
        ServiceCategory sc = new ServiceCategory();
        sc.setOrganizationId(orgId);
        sc.setCode(code);
        sc.setName(req.name().trim());
        sc.setDescription(req.description());
        return ApiResponse.ok(categoryRepo.save(sc));
    }

    @GetMapping("/services")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ServiceDto>> listServices() {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        return ApiResponse.ok(serviceRepo.findByOrganizationIdOrderByNameAsc(orgId).stream()
                .map(s -> toDto(s, orgId, branchId)).toList());
    }

    @PostMapping("/services")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    public ApiResponse<ServiceDto> createService(@Valid @RequestBody ServiceRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        String code = req.serviceCode().trim().toUpperCase();
        if (serviceRepo.findByOrganizationIdAndServiceCode(orgId, code).isPresent()) {
            throw new ConflictException("Service code already exists");
        }
        ServiceItem s = new ServiceItem();
        s.setOrganizationId(orgId);
        applyService(s, req, code);
        s = serviceRepo.save(s);
        return ApiResponse.ok(toDto(s, orgId, TenantContext.getBranchId()));
    }

    @PutMapping("/services/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    public ApiResponse<ServiceDto> updateService(@PathVariable UUID id, @Valid @RequestBody ServiceRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        ServiceItem s = serviceRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
        applyService(s, req, req.serviceCode().trim().toUpperCase());
        s = serviceRepo.save(s);
        return ApiResponse.ok(toDto(s, orgId, TenantContext.getBranchId()));
    }

    @PutMapping("/services/{id}/branch-price")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    public ApiResponse<ServiceDto> setBranchPrice(@PathVariable UUID id, @Valid @RequestBody BranchPriceRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        ServiceItem s = serviceRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
        BranchServicePrice bsp = branchPriceRepo.findByBranchIdAndServiceId(branchId, id).orElseGet(() -> {
            BranchServicePrice n = new BranchServicePrice();
            n.setOrganizationId(orgId);
            n.setBranchId(branchId);
            n.setServiceId(id);
            return n;
        });
        bsp.setLabourPrice(req.labourPrice());
        bsp.setActive(req.active() == null || req.active());
        branchPriceRepo.save(bsp);
        return ApiResponse.ok(toDto(s, orgId, branchId));
    }

    private void applyTax(TaxConfiguration t, TaxRequest req, String code) {
        BigDecimal half = req.totalRate().divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        t.setName(req.name().trim());
        t.setCode(code);
        t.setTotalRate(req.totalRate());
        t.setCgstRate(req.cgstRate() != null ? req.cgstRate() : half);
        t.setSgstRate(req.sgstRate() != null ? req.sgstRate() : half);
        t.setIgstRate(req.igstRate() != null ? req.igstRate() : req.totalRate());
        t.setSacHsnCode(req.sacHsnCode());
        if (req.active() != null) t.setActive(req.active());
    }

    private void applyService(ServiceItem s, ServiceRequest req, String code) {
        s.setServiceCode(code);
        s.setName(req.name().trim());
        s.setDescription(req.description());
        s.setCategoryId(req.categoryId());
        s.setVehicleCategoryId(req.vehicleCategoryId());
        s.setBrandId(req.brandId());
        s.setModelId(req.modelId());
        s.setTaxConfigId(req.taxConfigId());
        s.setLabourPrice(req.labourPrice());
        if (req.estimatedDurationMinutes() != null) s.setEstimatedDurationMinutes(req.estimatedDurationMinutes());
        if (req.active() != null) s.setActive(req.active());
    }

    private ServiceDto toDto(ServiceItem s, UUID orgId, UUID branchId) {
        String catName = categoryRepo.findById(s.getCategoryId()).map(ServiceCategory::getName).orElse("");
        BigDecimal effectivePrice = branchPriceRepo.findByBranchIdAndServiceId(branchId, s.getId())
                .filter(BranchServicePrice::isActive)
                .map(BranchServicePrice::getLabourPrice)
                .orElse(s.getLabourPrice());
        BigDecimal taxRate = s.getTaxConfigId() != null
                ? taxRepo.findByIdAndOrganizationId(s.getTaxConfigId(), orgId).map(TaxConfiguration::getTotalRate).orElse(BigDecimal.valueOf(18))
                : BigDecimal.valueOf(18);
        return new ServiceDto(
                s.getId(), s.getCategoryId(), catName, s.getVehicleCategoryId(), s.getBrandId(), s.getModelId(),
                s.getTaxConfigId(), taxRate, s.getServiceCode(), s.getName(), s.getDescription(),
                s.getLabourPrice(), effectivePrice, s.getEstimatedDurationMinutes(), s.isActive()
        );
    }

    public record TaxRequest(
            @NotBlank String name,
            @NotBlank String code,
            @NotNull @DecimalMin("0.00") BigDecimal totalRate,
            BigDecimal cgstRate, BigDecimal sgstRate, BigDecimal igstRate,
            String sacHsnCode, Boolean active
    ) {}

    public record CategoryRequest(@NotBlank String code, @NotBlank String name, String description) {}

    public record ServiceRequest(
            @NotNull UUID categoryId,
            UUID vehicleCategoryId, UUID brandId, UUID modelId, UUID taxConfigId,
            @NotBlank String serviceCode,
            @NotBlank String name,
            String description,
            @NotNull @DecimalMin("0.00") BigDecimal labourPrice,
            @Min(5) Integer estimatedDurationMinutes,
            Boolean active
    ) {}

    public record BranchPriceRequest(@NotNull @DecimalMin("0.00") BigDecimal labourPrice, Boolean active) {}

    public record ServiceDto(
            UUID id, UUID categoryId, String categoryName, UUID vehicleCategoryId, UUID brandId, UUID modelId,
            UUID taxConfigId, BigDecimal taxRate, String serviceCode, String name, String description,
            BigDecimal baseLabourPrice, BigDecimal effectiveLabourPrice, int estimatedDurationMinutes, boolean active
    ) {}
}
