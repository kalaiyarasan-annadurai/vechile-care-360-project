package com.vehiclecare360.notification;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationRepository repo;

    public NotificationController(NotificationRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<Notification>> list() {
        return ApiResponse.ok(repo.findByOrganizationIdAndRecipientUserIdOrderByCreatedAtDesc(
                TenantContext.getOrganizationId(), TenantContext.getUserId()));
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Notification> markRead(@PathVariable UUID id) {
        Notification n = repo.findByIdAndOrganizationId(id, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        n.setStatus("READ");
        return ApiResponse.ok(repo.save(n));
    }
}
