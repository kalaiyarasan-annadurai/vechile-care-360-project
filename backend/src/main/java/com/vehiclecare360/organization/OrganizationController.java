package com.vehiclecare360.organization;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController {
    private final OrganizationRepository organizationRepository;
    private final AuditService auditService;

    public OrganizationController(OrganizationRepository organizationRepository, AuditService auditService) {
        this.organizationRepository = organizationRepository;
        this.auditService = auditService;
    }

    @GetMapping("/current")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<OrgDto> current() {
        Organization org = organizationRepository.findById(TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        return ApiResponse.ok(OrgDto.from(org));
    }

    @PutMapping("/current")
    @PreAuthorize("hasAuthority('ORG_MANAGE')")
    public ApiResponse<OrgDto> update(@Valid @RequestBody UpdateOrgRequest req) {
        Organization org = organizationRepository.findById(TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        org.setName(req.name().trim());
        org.setLegalName(req.legalName());
        org.setGstin(req.gstin());
        if (req.stateCode() != null && !req.stateCode().isBlank()) org.setStateCode(req.stateCode().trim());
        if (req.stateName() != null && !req.stateName().isBlank()) org.setStateName(req.stateName().trim());
        org.setPhone(req.phone());
        org.setEmail(req.email());
        org.setAddress(req.address());
        if (req.invoicePrefix() != null && !req.invoicePrefix().isBlank()) {
            org.setInvoicePrefix(req.invoicePrefix().trim().toUpperCase());
        }
        org = organizationRepository.save(org);
        auditService.log("ORG_UPDATED", "ORGANIZATION", org.getId().toString(),
                "Updated organization profile & billing configuration");
        return ApiResponse.ok(OrgDto.from(org));
    }

    public record UpdateOrgRequest(
            @NotBlank String name,
            String legalName,
            String gstin,
            String stateCode,
            String stateName,
            String phone,
            String email,
            String address,
            String invoicePrefix
    ) {}

    public record OrgDto(
            UUID id, String name, String legalName, String gstin, String stateCode, String stateName,
            String phone, String email, String address, String timezone, String currencyCode, String invoicePrefix
    ) {
        public static OrgDto from(Organization o) {
            return new OrgDto(o.getId(), o.getName(), o.getLegalName(), o.getGstin(), o.getStateCode(),
                    o.getStateName(), o.getPhone(), o.getEmail(), o.getAddress(), o.getTimezone(),
                    o.getCurrencyCode(), o.getInvoicePrefix());
        }
    }
}
