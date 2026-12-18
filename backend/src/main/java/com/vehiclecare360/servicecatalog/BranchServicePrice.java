package com.vehiclecare360.servicecatalog;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "branch_service_prices")
public class BranchServicePrice {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false) private UUID branchId;
    @Column(name = "service_id", nullable = false) private UUID serviceId;
    @Column(name = "labour_price", nullable = false, precision = 14, scale = 2) private BigDecimal labourPrice;
    @Column(nullable = false) private boolean active = true;

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public UUID getServiceId() { return serviceId; }
    public void setServiceId(UUID serviceId) { this.serviceId = serviceId; }
    public BigDecimal getLabourPrice() { return labourPrice; }
    public void setLabourPrice(BigDecimal labourPrice) { this.labourPrice = labourPrice; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
