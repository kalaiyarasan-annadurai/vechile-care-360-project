package com.vehiclecare360.vehicle;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.ConflictException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/vehicle-catalog")
public class VehicleCatalogController {
    private final VehicleCategoryRepository categoryRepo;
    private final VehicleBrandRepository brandRepo;
    private final VehicleModelRepository modelRepo;

    public VehicleCatalogController(
            VehicleCategoryRepository categoryRepo,
            VehicleBrandRepository brandRepo,
            VehicleModelRepository modelRepo
    ) {
        this.categoryRepo = categoryRepo;
        this.brandRepo = brandRepo;
        this.modelRepo = modelRepo;
    }

    @GetMapping("/categories")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<VehicleCategory>> listCategories() {
        return ApiResponse.ok(categoryRepo.findByOrganizationIdOrderByNameAsc(TenantContext.getOrganizationId()));
    }

    @PostMapping("/categories")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    public ApiResponse<VehicleCategory> createCategory(@Valid @RequestBody CategoryRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        String code = req.code().trim().toUpperCase();
        if (categoryRepo.findByOrganizationIdAndCode(orgId, code).isPresent()) {
            throw new ConflictException("Vehicle category code already exists");
        }
        VehicleCategory cat = new VehicleCategory();
        cat.setOrganizationId(orgId);
        cat.setCode(code);
        cat.setName(req.name().trim());
        return ApiResponse.ok(categoryRepo.save(cat));
    }

    @GetMapping("/brands")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<VehicleBrand>> listBrands() {
        return ApiResponse.ok(brandRepo.findByOrganizationIdOrderByNameAsc(TenantContext.getOrganizationId()));
    }

    @PostMapping("/brands")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    public ApiResponse<VehicleBrand> createBrand(@Valid @RequestBody BrandRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        if (brandRepo.findByOrganizationIdAndNameIgnoreCase(orgId, req.name().trim()).isPresent()) {
            throw new ConflictException("Brand already exists");
        }
        VehicleBrand brand = new VehicleBrand();
        brand.setOrganizationId(orgId);
        brand.setName(req.name().trim());
        return ApiResponse.ok(brandRepo.save(brand));
    }

    @GetMapping("/models")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<VehicleModel>> listModels(@RequestParam(required = false) UUID brandId) {
        UUID orgId = TenantContext.getOrganizationId();
        if (brandId != null) {
            return ApiResponse.ok(modelRepo.findByOrganizationIdAndBrandIdOrderByNameAsc(orgId, brandId));
        }
        return ApiResponse.ok(modelRepo.findByOrganizationIdOrderByNameAsc(orgId));
    }

    @PostMapping("/models")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    public ApiResponse<VehicleModel> createModel(@Valid @RequestBody ModelRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        brandRepo.findByIdAndOrganizationId(req.brandId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Brand not found"));
        categoryRepo.findByIdAndOrganizationId(req.categoryId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        VehicleModel model = new VehicleModel();
        model.setOrganizationId(orgId);
        model.setBrandId(req.brandId());
        model.setCategoryId(req.categoryId());
        model.setName(req.name().trim());
        model.setFuelType(req.fuelType());
        return ApiResponse.ok(modelRepo.save(model));
    }

    public record CategoryRequest(@NotBlank String code, @NotBlank String name) {}
    public record BrandRequest(@NotBlank String name) {}
    public record ModelRequest(@NotNull UUID brandId, @NotNull UUID categoryId, @NotBlank String name, String fuelType) {}
}
