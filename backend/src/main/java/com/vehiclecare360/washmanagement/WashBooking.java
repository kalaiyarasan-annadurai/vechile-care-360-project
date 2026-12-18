package com.vehiclecare360.washmanagement;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "wash_bookings")
public class WashBooking {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false) private UUID branchId;
    @Column(name = "customer_id") private UUID customerId;
    @Column(name = "vehicle_id") private UUID vehicleId;
    @Column(name = "wash_service_id", nullable = false) private UUID washServiceId;
    @Column(name = "token_number", nullable = false, length = 30) private String tokenNumber;
    @Column(name = "booking_type", nullable = false, length = 20) private String bookingType = "WALK_IN";
    @Column(name = "customer_name_snapshot", length = 160) private String customerNameSnapshot;
    @Column(name = "customer_mobile_snapshot", length = 20) private String customerMobileSnapshot;
    @Column(name = "vehicle_reg_snapshot", nullable = false, length = 40) private String vehicleRegSnapshot;
    @Column(name = "vehicle_type_snapshot", length = 60) private String vehicleTypeSnapshot;
    @Column(name = "assigned_washer_id") private UUID assignedWasherId;
    @Column(nullable = false, length = 30) private String status = "RECEIVED";
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal price = BigDecimal.ZERO;
    @Column(name = "tax_rate", nullable = false, precision = 5, scale = 2) private BigDecimal taxRate = BigDecimal.valueOf(18);
    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2) private BigDecimal totalAmount = BigDecimal.ZERO;
    private String notes;
    @Column(name = "invoice_id") private UUID invoiceId;
    @Column(name = "received_at", nullable = false) private Instant receivedAt = Instant.now();
    @Column(name = "completed_at") private Instant completedAt;
    @Column(name = "delivered_at") private Instant deliveredAt;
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
    public UUID getWashServiceId() { return washServiceId; }
    public void setWashServiceId(UUID washServiceId) { this.washServiceId = washServiceId; }
    public String getTokenNumber() { return tokenNumber; }
    public void setTokenNumber(String tokenNumber) { this.tokenNumber = tokenNumber; }
    public String getBookingType() { return bookingType; }
    public void setBookingType(String bookingType) { this.bookingType = bookingType; }
    public String getCustomerNameSnapshot() { return customerNameSnapshot; }
    public void setCustomerNameSnapshot(String customerNameSnapshot) { this.customerNameSnapshot = customerNameSnapshot; }
    public String getCustomerMobileSnapshot() { return customerMobileSnapshot; }
    public void setCustomerMobileSnapshot(String customerMobileSnapshot) { this.customerMobileSnapshot = customerMobileSnapshot; }
    public String getVehicleRegSnapshot() { return vehicleRegSnapshot; }
    public void setVehicleRegSnapshot(String vehicleRegSnapshot) { this.vehicleRegSnapshot = vehicleRegSnapshot; }
    public String getVehicleTypeSnapshot() { return vehicleTypeSnapshot; }
    public void setVehicleTypeSnapshot(String vehicleTypeSnapshot) { this.vehicleTypeSnapshot = vehicleTypeSnapshot; }
    public UUID getAssignedWasherId() { return assignedWasherId; }
    public void setAssignedWasherId(UUID assignedWasherId) { this.assignedWasherId = assignedWasherId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public BigDecimal getTaxRate() { return taxRate; }
    public void setTaxRate(BigDecimal taxRate) { this.taxRate = taxRate; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public UUID getInvoiceId() { return invoiceId; }
    public void setInvoiceId(UUID invoiceId) { this.invoiceId = invoiceId; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }
}
