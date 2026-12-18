package com.vehiclecare360.washmanagement;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "wash_services")
public class WashServiceItem {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "vehicle_category_id") private UUID vehicleCategoryId;
    @Column(name = "tax_config_id") private UUID taxConfigId;
    @Column(nullable = false, length = 40) private String code;
    @Column(nullable = false, length = 140) private String name;
    private String description;
    @Column(name = "base_price", nullable = false, precision = 14, scale = 2) private BigDecimal basePrice = BigDecimal.ZERO;
    @Column(name = "estimated_minutes", nullable = false) private int estimatedMinutes = 30;
    @Column(nullable = false) private boolean active = true;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();
    @Column(name = "updated_at", nullable = false) private Instant updatedAt = Instant.now();

    @PreUpdate void onUpdate() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getVehicleCategoryId() { return vehicleCategoryId; }
    public void setVehicleCategoryId(UUID vehicleCategoryId) { this.vehicleCategoryId = vehicleCategoryId; }
    public UUID getTaxConfigId() { return taxConfigId; }
    public void setTaxConfigId(UUID taxConfigId) { this.taxConfigId = taxConfigId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getBasePrice() { return basePrice; }
    public void setBasePrice(BigDecimal basePrice) { this.basePrice = basePrice; }
    public int getEstimatedMinutes() { return estimatedMinutes; }
    public void setEstimatedMinutes(int estimatedMinutes) { this.estimatedMinutes = estimatedMinutes; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
