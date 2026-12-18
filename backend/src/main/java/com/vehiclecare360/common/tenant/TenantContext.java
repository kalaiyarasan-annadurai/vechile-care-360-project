package com.vehiclecare360.common.tenant;

import java.util.Set;
import java.util.UUID;

public final class TenantContext {
    private static final ThreadLocal<TenantInfo> CURRENT = new ThreadLocal<>();

    private TenantContext() {}

    public static void set(TenantInfo info) {
        CURRENT.set(info);
    }

    public static TenantInfo get() {
        return CURRENT.get();
    }

    public static UUID getOrganizationId() {
        TenantInfo info = CURRENT.get();
        if (info == null) {
            throw new IllegalStateException("TenantContext organizationId is not initialized");
        }
        return info.organizationId();
    }

    public static UUID getBranchId() {
        TenantInfo info = CURRENT.get();
        if (info == null || info.branchId() == null) {
            throw new IllegalStateException("TenantContext branchId is not initialized");
        }
        return info.branchId();
    }

    public static UUID getUserId() {
        TenantInfo info = CURRENT.get();
        return info != null ? info.userId() : null;
    }

    public static String getEmail() {
        TenantInfo info = CURRENT.get();
        return info != null ? info.email() : null;
    }

    public static boolean hasPermission(String permission) {
        TenantInfo info = CURRENT.get();
        return info != null && info.permissions().contains(permission);
    }

    public static boolean isOwner() {
        TenantInfo info = CURRENT.get();
        return info != null && info.roles().contains("OWNER");
    }

    public static void clear() {
        CURRENT.remove();
    }

    public record TenantInfo(
            UUID organizationId,
            UUID branchId,
            UUID userId,
            String email,
            Set<String> roles,
            Set<String> permissions,
            Set<UUID> allowedBranchIds,
            String clientIp
    ) {}
}
