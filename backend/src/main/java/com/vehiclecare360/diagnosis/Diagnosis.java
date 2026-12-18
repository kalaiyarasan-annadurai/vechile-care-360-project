package com.vehiclecare360.diagnosis;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "diagnoses")
public class Diagnosis {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false) private UUID branchId;
    @Column(name = "job_card_id", nullable = false) private UUID jobCardId;
    @Column(name = "version_number", nullable = false) private int versionNumber = 1;
    @Column(name = "parent_diagnosis_id") private UUID parentDiagnosisId;
    @Column(nullable = false, length = 200) private String title;
    @Column(nullable = false) private String details;
    @Column(name = "confidence_status", nullable = false, length = 20) private String confidenceStatus = "SUSPECTED";
    @Column(name = "diagnosed_by") private UUID diagnosedBy;
    @Column(name = "diagnosed_at", nullable = false) private Instant diagnosedAt = Instant.now();
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public UUID getJobCardId() { return jobCardId; }
    public void setJobCardId(UUID jobCardId) { this.jobCardId = jobCardId; }
    public int getVersionNumber() { return versionNumber; }
    public void setVersionNumber(int versionNumber) { this.versionNumber = versionNumber; }
    public UUID getParentDiagnosisId() { return parentDiagnosisId; }
    public void setParentDiagnosisId(UUID parentDiagnosisId) { this.parentDiagnosisId = parentDiagnosisId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }
    public String getConfidenceStatus() { return confidenceStatus; }
    public void setConfidenceStatus(String confidenceStatus) { this.confidenceStatus = confidenceStatus; }
    public UUID getDiagnosedBy() { return diagnosedBy; }
    public void setDiagnosedBy(UUID diagnosedBy) { this.diagnosedBy = diagnosedBy; }
    public Instant getDiagnosedAt() { return diagnosedAt; }
}
