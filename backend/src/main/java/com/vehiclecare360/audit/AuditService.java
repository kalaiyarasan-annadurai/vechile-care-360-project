package com.vehiclecare360.audit;

import com.vehiclecare360.common.tenant.TenantContext;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class AuditService {
    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void log(String action, String entityType, String entityId, String summary) {
        log(action, entityType, entityId, summary, null);
    }

    public void log(String action, String entityType, String entityId, String summary, String detailsJson) {
        TenantContext.TenantInfo info = TenantContext.get();
        if (info == null) return;
        logForOrg(info.organizationId(), info.branchId(), info.userId(), info.email(), info.clientIp(),
                action, entityType, entityId, summary, detailsJson);
    }

    public void logForOrg(UUID orgId, UUID branchId, UUID actorId, String actorEmail, String ip,
                          String action, String entityType, String entityId, String summary, String detailsJson) {
        AuditLog log = new AuditLog();
        log.setOrganizationId(orgId);
        log.setBranchId(branchId);
        log.setActorUserId(actorId);
        log.setActorEmail(actorEmail);
        log.setIpAddress(ip);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setSummary(summary);
        log.setDetailsJson(detailsJson);
        auditLogRepository.save(log);
    }
}
