package com.vehiclecare360.servicecatalog;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "services")
public class ServiceItem {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "category_id", nullable = false) private UUID categoryId;
    @Column(name = "vehicle_category_id") private UUID vehicleCategoryId;
    @Column(name = "brand_id") private UUID brandId;
    @Column(name = "model_id") private UUID modelId;
    @Column(name = "tax_config_id") private UUID taxConfigId;
    @Column(name = "service_code", nullable = false, length = 40) private String serviceCode;
    @Column(nullable = false, length = 160) private String name;
    private String description;
    @Column(name = "labour_price", nullable = false, precision = 14, scale = 2) private BigDecimal labourPrice = BigDecimal.ZERO;
    @Column(name = "estimated_duration_minutes", nullable = false) private int estimatedDurationMinutes = 60;
    @Column(nullable = false) private boolean active = true;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();
    @Column(name = "updated_at", nullable = false) private Instant updatedAt = Instant.now();

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getCategoryId() { return categoryId; }
    public void setCategoryId(UUID categoryId) { this.categoryId = categoryId; }
    public UUID getVehicleCategoryId() { return vehicleCategoryId; }
    public void setVehicleCategoryId(UUID vehicleCategoryId) { this.vehicleCategoryId = vehicleCategoryId; }
    public UUID getBrandId() { return brandId; }
    public void setBrandId(UUID brandId) { this.brandId = brandId; }
    public UUID getModelId() { return modelId; }
    public void setModelId(UUID modelId) { this.modelId = modelId; }
    public UUID getTaxConfigId() { return taxConfigId; }
    public void setTaxConfigId(UUID taxConfigId) { this.taxConfigId = taxConfigId; }
    public String getServiceCode() { return serviceCode; }
    public void setServiceCode(String serviceCode) { this.serviceCode = serviceCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getLabourPrice() { return labourPrice; }
    public void setLabourPrice(BigDecimal labourPrice) { this.labourPrice = labourPrice; }
    public int getEstimatedDurationMinutes() { return estimatedDurationMinutes; }
    public void setEstimatedDurationMinutes(int estimatedDurationMinutes) { this.estimatedDurationMinutes = estimatedDurationMinutes; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
