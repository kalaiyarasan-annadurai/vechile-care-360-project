package com.vehiclecare360.repair;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "repair_records")
public class RepairRecord {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false) private UUID branchId;
    @Column(name = "job_card_id", nullable = false) private UUID jobCardId;
    @Column(name = "diagnosis_id") private UUID diagnosisId;
    @Column(name = "mechanic_id") private UUID mechanicId;
    @Column(nullable = false) private String description;
    @Column(name = "additional_findings") private String additionalFindings;
    @Column(name = "quality_check_notes") private String qualityCheckNotes;
    @Column(name = "warranty_info", length = 200) private String warrantyInfo;
    @Column(name = "started_at") private Instant startedAt;
    @Column(name = "completed_at") private Instant completedAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public UUID getJobCardId() { return jobCardId; }
    public void setJobCardId(UUID jobCardId) { this.jobCardId = jobCardId; }
    public UUID getDiagnosisId() { return diagnosisId; }
    public void setDiagnosisId(UUID diagnosisId) { this.diagnosisId = diagnosisId; }
    public UUID getMechanicId() { return mechanicId; }
    public void setMechanicId(UUID mechanicId) { this.mechanicId = mechanicId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getAdditionalFindings() { return additionalFindings; }
    public void setAdditionalFindings(String additionalFindings) { this.additionalFindings = additionalFindings; }
    public String getQualityCheckNotes() { return qualityCheckNotes; }
    public void setQualityCheckNotes(String qualityCheckNotes) { this.qualityCheckNotes = qualityCheckNotes; }
    public String getWarrantyInfo() { return warrantyInfo; }
    public void setWarrantyInfo(String warrantyInfo) { this.warrantyInfo = warrantyInfo; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
