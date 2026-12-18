package com.vehiclecare360.jobcard;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "job_cards")
public class JobCard {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false) private UUID branchId;
    @Column(name = "customer_id") private UUID customerId;
    @Column(name = "vehicle_id") private UUID vehicleId;
    @Column(name = "job_card_number", nullable = false, length = 40) private String jobCardNumber;
    @Column(name = "arrival_at", nullable = false) private Instant arrivalAt = Instant.now();
    @Column(name = "odometer_reading", nullable = false) private int odometerReading = 0;
    @Column(name = "fuel_level", length = 30) private String fuelLevel;
    @Column(name = "vehicle_condition") private String vehicleCondition;
    @Column(name = "existing_damage") private String existingDamage;
    @Column(name = "initial_inspection_notes") private String initialInspectionNotes;
    @Column(name = "assigned_mechanic_id") private UUID assignedMechanicId;
    @Column(name = "estimated_delivery_at") private Instant estimatedDeliveryAt;
    @Column(name = "estimate_amount", nullable = false, precision = 14, scale = 2) private BigDecimal estimateAmount = BigDecimal.ZERO;
    @Column(name = "approval_status", nullable = false, length = 30) private String approvalStatus = "PENDING";
    @Column(name = "approved_at") private Instant approvedAt;
    @Column(name = "approved_by_name", length = 140) private String approvedByName;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40) private JobStatus status = JobStatus.VEHICLE_RECEIVED;
    @Column(name = "delivered_at") private Instant deliveredAt;
    @Column(name = "created_by") private UUID createdBy;

    // Customer & Vehicle Snapshots (preserved even after later linking)
    @Column(name = "customer_name_snapshot", length = 160) private String customerNameSnapshot;
    @Column(name = "customer_mobile_snapshot", length = 20) private String customerMobileSnapshot;
    @Column(name = "customer_alt_mobile_snapshot", length = 20) private String customerAltMobileSnapshot;
    @Column(name = "customer_email_snapshot", length = 160) private String customerEmailSnapshot;
    @Column(name = "customer_address_snapshot") private String customerAddressSnapshot;
    @Column(name = "customer_city_snapshot", length = 80) private String customerCitySnapshot;
    @Column(name = "customer_state_snapshot", length = 80) private String customerStateSnapshot;
    @Column(name = "customer_postal_code_snapshot", length = 20) private String customerPostalCodeSnapshot;
    @Column(name = "customer_notes_snapshot") private String customerNotesSnapshot;

    @Column(name = "vehicle_category_id") private UUID vehicleCategoryId;
    @Column(name = "vehicle_brand_id") private UUID vehicleBrandId;
    @Column(name = "vehicle_model_id") private UUID vehicleModelId;
    @Column(name = "vehicle_category_snapshot", length = 100) private String vehicleCategorySnapshot;
    @Column(name = "vehicle_brand_snapshot", length = 100) private String vehicleBrandSnapshot;
    @Column(name = "vehicle_model_snapshot", length = 120) private String vehicleModelSnapshot;
    @Column(name = "vehicle_registration_snapshot", length = 40) private String vehicleRegistrationSnapshot;
    @Column(name = "vehicle_registration_normalized", length = 40) private String vehicleRegistrationNormalized;
    @Column(name = "vehicle_variant_snapshot", length = 80) private String vehicleVariantSnapshot;
    @Column(name = "vehicle_year_snapshot") private Integer vehicleYearSnapshot;
    @Column(name = "vehicle_fuel_type_snapshot", length = 30) private String vehicleFuelTypeSnapshot;
    @Column(name = "vehicle_colour_snapshot", length = 40) private String vehicleColourSnapshot;
    @Column(name = "vehicle_vin_snapshot", length = 60) private String vehicleVinSnapshot;
    @Column(name = "vehicle_engine_snapshot", length = 60) private String vehicleEngineSnapshot;

    @Column(name = "ownership_mismatch_override", nullable = false) private boolean ownershipMismatchOverride = false;
    @Column(name = "ownership_mismatch_reason") private String ownershipMismatchReason;
    @Column(name = "service_type_id") private UUID serviceTypeId;
    @Column(name = "idempotency_key", length = 120) private String idempotencyKey;

    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();
    @Column(name = "updated_at", nullable = false) private Instant updatedAt = Instant.now();

    @PreUpdate void onUpdate() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public UUID getCustomerId() { return customerId; }
    public void setCustomerId(UUID customerId) { this.customerId = customerId; }
    public UUID getVehicleId() { return vehicleId; }
    public void setVehicleId(UUID vehicleId) { this.vehicleId = vehicleId; }
    public String getJobCardNumber() { return jobCardNumber; }
    public void setJobCardNumber(String jobCardNumber) { this.jobCardNumber = jobCardNumber; }
    public Instant getArrivalAt() { return arrivalAt; }
    public void setArrivalAt(Instant arrivalAt) { this.arrivalAt = arrivalAt; }
    public int getOdometerReading() { return odometerReading; }
    public void setOdometerReading(int odometerReading) { this.odometerReading = odometerReading; }
    public String getFuelLevel() { return fuelLevel; }
    public void setFuelLevel(String fuelLevel) { this.fuelLevel = fuelLevel; }
    public String getVehicleCondition() { return vehicleCondition; }
    public void setVehicleCondition(String vehicleCondition) { this.vehicleCondition = vehicleCondition; }
    public String getExistingDamage() { return existingDamage; }
    public void setExistingDamage(String existingDamage) { this.existingDamage = existingDamage; }
    public String getInitialInspectionNotes() { return initialInspectionNotes; }
    public void setInitialInspectionNotes(String initialInspectionNotes) { this.initialInspectionNotes = initialInspectionNotes; }
    public UUID getAssignedMechanicId() { return assignedMechanicId; }
    public void setAssignedMechanicId(UUID assignedMechanicId) { this.assignedMechanicId = assignedMechanicId; }
    public Instant getEstimatedDeliveryAt() { return estimatedDeliveryAt; }
    public void setEstimatedDeliveryAt(Instant estimatedDeliveryAt) { this.estimatedDeliveryAt = estimatedDeliveryAt; }
    public BigDecimal getEstimateAmount() { return estimateAmount; }
    public void setEstimateAmount(BigDecimal estimateAmount) { this.estimateAmount = estimateAmount; }
    public String getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(String approvalStatus) { this.approvalStatus = approvalStatus; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
    public String getApprovedByName() { return approvedByName; }
    public void setApprovedByName(String approvedByName) { this.approvedByName = approvedByName; }
    public JobStatus getStatus() { return status; }
    public void setStatus(JobStatus status) { this.status = status; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }

    public String getCustomerNameSnapshot() { return customerNameSnapshot; }
    public void setCustomerNameSnapshot(String customerNameSnapshot) { this.customerNameSnapshot = customerNameSnapshot; }
    public String getCustomerMobileSnapshot() { return customerMobileSnapshot; }
    public void setCustomerMobileSnapshot(String customerMobileSnapshot) { this.customerMobileSnapshot = customerMobileSnapshot; }
    public String getCustomerAltMobileSnapshot() { return customerAltMobileSnapshot; }
    public void setCustomerAltMobileSnapshot(String customerAltMobileSnapshot) { this.customerAltMobileSnapshot = customerAltMobileSnapshot; }
    public String getCustomerEmailSnapshot() { return customerEmailSnapshot; }
    public void setCustomerEmailSnapshot(String customerEmailSnapshot) { this.customerEmailSnapshot = customerEmailSnapshot; }
    public String getCustomerAddressSnapshot() { return customerAddressSnapshot; }
    public void setCustomerAddressSnapshot(String customerAddressSnapshot) { this.customerAddressSnapshot = customerAddressSnapshot; }
    public String getCustomerCitySnapshot() { return customerCitySnapshot; }
    public void setCustomerCitySnapshot(String customerCitySnapshot) { this.customerCitySnapshot = customerCitySnapshot; }
    public String getCustomerStateSnapshot() { return customerStateSnapshot; }
    public void setCustomerStateSnapshot(String customerStateSnapshot) { this.customerStateSnapshot = customerStateSnapshot; }
    public String getCustomerPostalCodeSnapshot() { return customerPostalCodeSnapshot; }
    public void setCustomerPostalCodeSnapshot(String customerPostalCodeSnapshot) { this.customerPostalCodeSnapshot = customerPostalCodeSnapshot; }
    public String getCustomerNotesSnapshot() { return customerNotesSnapshot; }
    public void setCustomerNotesSnapshot(String customerNotesSnapshot) { this.customerNotesSnapshot = customerNotesSnapshot; }

    public UUID getVehicleCategoryId() { return vehicleCategoryId; }
    public void setVehicleCategoryId(UUID vehicleCategoryId) { this.vehicleCategoryId = vehicleCategoryId; }
    public UUID getVehicleBrandId() { return vehicleBrandId; }
    public void setVehicleBrandId(UUID vehicleBrandId) { this.vehicleBrandId = vehicleBrandId; }
    public UUID getVehicleModelId() { return vehicleModelId; }
    public void setVehicleModelId(UUID vehicleModelId) { this.vehicleModelId = vehicleModelId; }
    public String getVehicleCategorySnapshot() { return vehicleCategorySnapshot; }
    public void setVehicleCategorySnapshot(String vehicleCategorySnapshot) { this.vehicleCategorySnapshot = vehicleCategorySnapshot; }
    public String getVehicleBrandSnapshot() { return vehicleBrandSnapshot; }
    public void setVehicleBrandSnapshot(String vehicleBrandSnapshot) { this.vehicleBrandSnapshot = vehicleBrandSnapshot; }
    public String getVehicleModelSnapshot() { return vehicleModelSnapshot; }
    public void setVehicleModelSnapshot(String vehicleModelSnapshot) { this.vehicleModelSnapshot = vehicleModelSnapshot; }
    public String getVehicleRegistrationSnapshot() { return vehicleRegistrationSnapshot; }
    public void setVehicleRegistrationSnapshot(String vehicleRegistrationSnapshot) { this.vehicleRegistrationSnapshot = vehicleRegistrationSnapshot; }
    public String getVehicleRegistrationNormalized() { return vehicleRegistrationNormalized; }
    public void setVehicleRegistrationNormalized(String vehicleRegistrationNormalized) { this.vehicleRegistrationNormalized = vehicleRegistrationNormalized; }
    public String getVehicleVariantSnapshot() { return vehicleVariantSnapshot; }
    public void setVehicleVariantSnapshot(String vehicleVariantSnapshot) { this.vehicleVariantSnapshot = vehicleVariantSnapshot; }
    public Integer getVehicleYearSnapshot() { return vehicleYearSnapshot; }
    public void setVehicleYearSnapshot(Integer vehicleYearSnapshot) { this.vehicleYearSnapshot = vehicleYearSnapshot; }
    public String getVehicleFuelTypeSnapshot() { return vehicleFuelTypeSnapshot; }
    public void setVehicleFuelTypeSnapshot(String vehicleFuelTypeSnapshot) { this.vehicleFuelTypeSnapshot = vehicleFuelTypeSnapshot; }
    public String getVehicleColourSnapshot() { return vehicleColourSnapshot; }
    public void setVehicleColourSnapshot(String vehicleColourSnapshot) { this.vehicleColourSnapshot = vehicleColourSnapshot; }
    public String getVehicleVinSnapshot() { return vehicleVinSnapshot; }
    public void setVehicleVinSnapshot(String vehicleVinSnapshot) { this.vehicleVinSnapshot = vehicleVinSnapshot; }
    public String getVehicleEngineSnapshot() { return vehicleEngineSnapshot; }
    public void setVehicleEngineSnapshot(String vehicleEngineSnapshot) { this.vehicleEngineSnapshot = vehicleEngineSnapshot; }

    public boolean isOwnershipMismatchOverride() { return ownershipMismatchOverride; }
    public void setOwnershipMismatchOverride(boolean ownershipMismatchOverride) { this.ownershipMismatchOverride = ownershipMismatchOverride; }
    public String getOwnershipMismatchReason() { return ownershipMismatchReason; }
    public void setOwnershipMismatchReason(String ownershipMismatchReason) { this.ownershipMismatchReason = ownershipMismatchReason; }
    public UUID getServiceTypeId() { return serviceTypeId; }
    public void setServiceTypeId(UUID serviceTypeId) { this.serviceTypeId = serviceTypeId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
}
