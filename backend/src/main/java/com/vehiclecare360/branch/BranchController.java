package com.vehiclecare360.branch;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.ConflictException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/branches")
public class BranchController {
    private final BranchRepository branchRepository;
    private final AuditService auditService;

    public BranchController(BranchRepository branchRepository, AuditService auditService) {
        this.branchRepository = branchRepository;
        this.auditService = auditService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<BranchDto>> list() {
        TenantContext.TenantInfo info = TenantContext.get();
        List<Branch> all = branchRepository.findByOrganizationIdOrderByPrimaryDescNameAsc(info.organizationId());
        if (!TenantContext.isOwner()) {
            all = all.stream().filter(b -> info.allowedBranchIds().contains(b.getId())).toList();
        }
        return ApiResponse.ok(all.stream().map(BranchDto::from).toList());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('BRANCH_MANAGE')")
    public ApiResponse<BranchDto> create(@Valid @RequestBody BranchRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        String code = req.code().trim().toUpperCase();
        if (branchRepository.existsByOrganizationIdAndCode(orgId, code)) {
            throw new ConflictException("Branch code already exists: " + code);
        }
        Branch b = new Branch();
        b.setOrganizationId(orgId);
        b.setCode(code);
        b.setName(req.name().trim());
        b.setPhone(req.phone());
        b.setEmail(req.email());
        b.setAddress(req.address());
        b.setCity(req.city());
        if (req.state() != null && !req.state().isBlank()) b.setState(req.state());
        if (req.stateCode() != null && !req.stateCode().isBlank()) b.setStateCode(req.stateCode());
        b.setPostalCode(req.postalCode());
        b.setGstin(req.gstin());
        b.setActive(true);
        b = branchRepository.save(b);
        auditService.log("BRANCH_CREATED", "BRANCH", b.getId().toString(),
                "Created branch " + b.getName() + " (" + b.getCode() + ")");
        return ApiResponse.ok(BranchDto.from(b));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('BRANCH_MANAGE')")
    public ApiResponse<BranchDto> update(@PathVariable UUID id, @Valid @RequestBody BranchRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        Branch b = branchRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        b.setName(req.name().trim());
        b.setPhone(req.phone());
        b.setEmail(req.email());
        b.setAddress(req.address());
        b.setCity(req.city());
        if (req.state() != null && !req.state().isBlank()) b.setState(req.state());
        if (req.stateCode() != null && !req.stateCode().isBlank()) b.setStateCode(req.stateCode());
        b.setPostalCode(req.postalCode());
        b.setGstin(req.gstin());
        if (req.active() != null) b.setActive(req.active());
        b = branchRepository.save(b);
        auditService.log("BRANCH_UPDATED", "BRANCH", b.getId().toString(),
                "Updated branch " + b.getName());
        return ApiResponse.ok(BranchDto.from(b));
    }

    public record BranchRequest(
            @NotBlank String code,
            @NotBlank String name,
            String phone,
            String email,
            String address,
            String city,
            String state,
            String stateCode,
            String postalCode,
            String gstin,
            Boolean active
    ) {}

    public record BranchDto(
            UUID id, String code, String name, String phone, String email,
            String address, String city, String state, String stateCode,
            String postalCode, String gstin, boolean primary, boolean active
    ) {
        public static BranchDto from(Branch b) {
            return new BranchDto(b.getId(), b.getCode(), b.getName(), b.getPhone(), b.getEmail(),
                    b.getAddress(), b.getCity(), b.getState(), b.getStateCode(), b.getPostalCode(),
                    b.getGstin(), b.isPrimary(), b.isActive());
        }
    }
}
