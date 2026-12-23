package com.vehiclecare360.jobcard;

import java.util.List;
import java.util.Map;
import java.util.Set;

public enum JobStatus {
    // Legacy statuses retained for backward compatibility with existing database rows
    DRAFT,
    VEHICLE_RECEIVED,
    INSPECTION_PENDING,
    DIAGNOSIS_IN_PROGRESS,
    ESTIMATE_PENDING,
    WAITING_FOR_CUSTOMER_APPROVAL,
    APPROVED,
    REPAIR_IN_PROGRESS,
    WAITING_FOR_PARTS,
    QUALITY_CHECK,
    READY_FOR_DELIVERY,
    DELIVERED,
    CANCELLED;

    /**
     * Simplified workshop workflow shown to staff:
     * Received -> In Progress -> Ready -> Delivered (plus optional Cancel).
     */
    public static final List<JobStatus> ACTIVE_WORKFLOW_STATUSES = List.of(
            VEHICLE_RECEIVED,
            REPAIR_IN_PROGRESS,
            READY_FOR_DELIVERY,
            DELIVERED
    );

    public static final Set<JobStatus> CLOSED_STATUSES = Set.of(DELIVERED, CANCELLED);

    private static final Set<JobStatus> ALLOWED_FROM_ACTIVE = Set.of(
            VEHICLE_RECEIVED,
            REPAIR_IN_PROGRESS,
            READY_FOR_DELIVERY,
            DELIVERED,
            CANCELLED
    );

    private static final Map<JobStatus, Set<JobStatus>> TRANSITIONS = Map.ofEntries(
            Map.entry(DRAFT, ALLOWED_FROM_ACTIVE),
            Map.entry(VEHICLE_RECEIVED, ALLOWED_FROM_ACTIVE),
            Map.entry(INSPECTION_PENDING, ALLOWED_FROM_ACTIVE),
            Map.entry(DIAGNOSIS_IN_PROGRESS, ALLOWED_FROM_ACTIVE),
            Map.entry(ESTIMATE_PENDING, ALLOWED_FROM_ACTIVE),
            Map.entry(WAITING_FOR_CUSTOMER_APPROVAL, ALLOWED_FROM_ACTIVE),
            Map.entry(APPROVED, ALLOWED_FROM_ACTIVE),
            Map.entry(REPAIR_IN_PROGRESS, ALLOWED_FROM_ACTIVE),
            Map.entry(WAITING_FOR_PARTS, ALLOWED_FROM_ACTIVE),
            Map.entry(QUALITY_CHECK, ALLOWED_FROM_ACTIVE),
            Map.entry(READY_FOR_DELIVERY, ALLOWED_FROM_ACTIVE),
            Map.entry(DELIVERED, Set.of()),
            Map.entry(CANCELLED, Set.of())
    );

    public boolean canTransitionTo(JobStatus next) {
        if (next == null || next == this) return false;
        return TRANSITIONS.getOrDefault(this, Set.of()).contains(next);
    }

    public boolean isClosed() {
        return CLOSED_STATUSES.contains(this);
    }
}
