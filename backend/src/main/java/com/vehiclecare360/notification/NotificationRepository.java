package com.vehiclecare360.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    List<Notification> findByOrganizationIdAndRecipientUserIdOrderByCreatedAtDesc(UUID organizationId, UUID userId);
    Optional<Notification> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
