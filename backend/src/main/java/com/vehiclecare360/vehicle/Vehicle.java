package com.vehiclecare360.vehicle;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "customer_id") private UUID customerId;
    @Column(name = "category_id", nullable = false) private UUID categoryId;
    @Column(name = "brand_id", nullable = false) private UUID brandId;
    @Column(name = "model_id") private UUID modelId;
    @Column(name = "registration_number", length = 40) private String registrationNumber;
    @Column(name = "registration_number_normalized", length = 40) private String registrationNumberNormalized;
    @Column(length = 80) private String variant;
    @Column(name = "manufacturing_year") private Integer manufacturingYear;
    @Column(name = "fuel_type", length = 30) private String fuelType;
    @Column(length = 40) private String colour;
    @Column(name = "vin_number", length = 60) private String vinNumber;
    @Column(name = "engine_number", length = 60) private String engineNumber;
    @Column(name = "current_odometer", nullable = false) private int currentOdometer = 0;
    private String notes;
    @Column(name = "is_incomplete", nullable = false) private boolean incomplete = false;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();
    @Column(name = "updated_at", nullable = false) private Instant updatedAt = Instant.now();

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    public static String normalizeRegNo(String raw) {
        return raw == null ? "" : raw.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
    }

    /**
     * Format Indian vehicle registration numbers in uppercase with spaces, e.g.:
     * "Tn11bs4050" -> "TN 11 BS 4050"
     * "TN70D5313"  -> "TN 70 D 5313"
     * "tn 70-d-5313" -> "TN 70 D 5313"
     * "22BH1234AA" -> "22 BH 1234 AA"
     */
    public static String formatRegNo(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return null;
        String compact = normalizeRegNo(trimmed);
        if (compact.isEmpty()) return null;

        // Standard Indian plate: 2 letters + 1-2 digits + 0-3 letters + 1-4 digits
        var std = java.util.regex.Pattern.compile("^([A-Z]{2})(\\d{1,2})([A-Z]{0,3})(\\d{1,4})$").matcher(compact);
        if (std.matches()) {
            StringBuilder sb = new StringBuilder();
            sb.append(std.group(1)).append(' ').append(std.group(2));
            if (!std.group(3).isEmpty()) {
                sb.append(' ').append(std.group(3));
            }
            sb.append(' ').append(std.group(4));
            return sb.toString();
        }

        // BH series: 2 digits + BH + 4 digits + 1-2 letters
        var bh = java.util.regex.Pattern.compile("^(\\d{2})(BH)(\\d{1,4})([A-Z]{1,2})$").matcher(compact);
        if (bh.matches()) {
            return bh.group(1) + " " + bh.group(2) + " " + bh.group(3) + " " + bh.group(4);
        }

        // Fallback: uppercase, replace hyphens/underscores with spaces, collapse whitespace
        return trimmed.toUpperCase().replaceAll("[-_]+", " ").replaceAll("\\s+", " ").trim();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getCustomerId() { return customerId; }
    public void setCustomerId(UUID customerId) { this.customerId = customerId; }
    public UUID getCategoryId() { return categoryId; }
    public void setCategoryId(UUID categoryId) { this.categoryId = categoryId; }
    public UUID getBrandId() { return brandId; }
    public void setBrandId(UUID brandId) { this.brandId = brandId; }
    public UUID getModelId() { return modelId; }
    public void setModelId(UUID modelId) { this.modelId = modelId; }
    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }
    public String getRegistrationNumberNormalized() { return registrationNumberNormalized; }
    public void setRegistrationNumberNormalized(String registrationNumberNormalized) { this.registrationNumberNormalized = registrationNumberNormalized; }
    public String getVariant() { return variant; }
    public void setVariant(String variant) { this.variant = variant; }
    public Integer getManufacturingYear() { return manufacturingYear; }
    public void setManufacturingYear(Integer manufacturingYear) { this.manufacturingYear = manufacturingYear; }
    public String getFuelType() { return fuelType; }
    public void setFuelType(String fuelType) { this.fuelType = fuelType; }
    public String getColour() { return colour; }
    public void setColour(String colour) { this.colour = colour; }
    public String getVinNumber() { return vinNumber; }
    public void setVinNumber(String vinNumber) { this.vinNumber = vinNumber; }
    public String getEngineNumber() { return engineNumber; }
    public void setEngineNumber(String engineNumber) { this.engineNumber = engineNumber; }
    public int getCurrentOdometer() { return currentOdometer; }
    public void setCurrentOdometer(int currentOdometer) { this.currentOdometer = currentOdometer; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public boolean isIncomplete() { return incomplete; }
    public void setIncomplete(boolean incomplete) { this.incomplete = incomplete; }
    public Instant getCreatedAt() { return createdAt; }
}
