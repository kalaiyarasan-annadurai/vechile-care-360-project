package com.vehiclecare360.identity;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, java.util.UUID> {
    Optional<Role> findByCode(String code);
}
