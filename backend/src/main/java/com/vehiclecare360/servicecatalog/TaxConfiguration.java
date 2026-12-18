package com.vehiclecare360.servicecatalog;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "tax_configurations")
public class TaxConfiguration {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(nullable = false, length = 100) private String name;
    @Column(nullable = false, length = 40) private String code;
    @Column(name = "total_rate", nullable = false, precision = 5, scale = 2) private BigDecimal totalRate;
    @Column(name = "cgst_rate", nullable = false, precision = 5, scale = 2) private BigDecimal cgstRate;
    @Column(name = "sgst_rate", nullable = false, precision = 5, scale = 2) private BigDecimal sgstRate;
    @Column(name = "igst_rate", nullable = false, precision = 5, scale = 2) private BigDecimal igstRate;
    @Column(name = "sac_hsn_code", length = 20) private String sacHsnCode;
    @Column(nullable = false) private boolean active = true;

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public BigDecimal getTotalRate() { return totalRate; }
    public void setTotalRate(BigDecimal totalRate) { this.totalRate = totalRate; }
    public BigDecimal getCgstRate() { return cgstRate; }
    public void setCgstRate(BigDecimal cgstRate) { this.cgstRate = cgstRate; }
    public BigDecimal getSgstRate() { return sgstRate; }
    public void setSgstRate(BigDecimal sgstRate) { this.sgstRate = sgstRate; }
    public BigDecimal getIgstRate() { return igstRate; }
    public void setIgstRate(BigDecimal igstRate) { this.igstRate = igstRate; }
    public String getSacHsnCode() { return sacHsnCode; }
    public void setSacHsnCode(String sacHsnCode) { this.sacHsnCode = sacHsnCode; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
