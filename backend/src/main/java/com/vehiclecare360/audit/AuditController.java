package com.vehiclecare360.audit;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.api.PageResponse;
import com.vehiclecare360.common.tenant.TenantContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditController {
    private final AuditLogRepository auditLogRepository;

    public AuditController(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('AUDIT_VIEW')")
    public ApiResponse<PageResponse<AuditDto>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size
    ) {
        var result = auditLogRepository.findByOrganizationIdOrderByCreatedAtDesc(
                TenantContext.getOrganizationId(),
                PageRequest.of(page, Math.min(size, 100))
        );
        return ApiResponse.ok(PageResponse.from(result, AuditDto::from));
    }

    public record AuditDto(
            UUID id, UUID branchId, String actorEmail, String action,
            String entityType, String entityId, String summary, Instant createdAt
    ) {
        public static AuditDto from(AuditLog a) {
            return new AuditDto(a.getId(), a.getBranchId(), a.getActorEmail(), a.getAction(),
                    a.getEntityType(), a.getEntityId(), a.getSummary(), a.getCreatedAt());
        }
    }
}
