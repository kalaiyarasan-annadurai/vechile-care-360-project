package com.vehiclecare360.vehicle;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "vehicle_models")
public class VehicleModel {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "brand_id", nullable = false) private UUID brandId;
    @Column(name = "category_id", nullable = false) private UUID categoryId;
    @Column(nullable = false, length = 120) private String name;
    @Column(name = "fuel_type", length = 30) private String fuelType;
    @Column(nullable = false) private boolean active = true;

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getBrandId() { return brandId; }
    public void setBrandId(UUID brandId) { this.brandId = brandId; }
    public UUID getCategoryId() { return categoryId; }
    public void setCategoryId(UUID categoryId) { this.categoryId = categoryId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getFuelType() { return fuelType; }
    public void setFuelType(String fuelType) { this.fuelType = fuelType; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
