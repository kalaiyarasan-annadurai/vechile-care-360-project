package com.vehiclecare360.identity;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByIdAndOrganizationId(UUID id, UUID organizationId);
    List<User> findByOrganizationIdOrderByFullNameAsc(UUID organizationId);
    boolean existsByEmailIgnoreCase(String email);
}
