package com.vehiclecare360.jobcard;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/job-cards")
public class JobCardController {
    private final JobCardService jobCardService;
    private final JobCardPdfService pdfService;

    public JobCardController(JobCardService jobCardService, JobCardPdfService pdfService) {
        this.jobCardService = jobCardService;
        this.pdfService = pdfService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('JOBCARD_READ')")
    public ApiResponse<PageResponse<JobCardService.JobCardSummaryDto>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String stateGroup,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly,
            @RequestParam(required = false) UUID mechanicId,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        String effectiveGroup = activeOnly ? "ACTIVE" : stateGroup;
        return ApiResponse.ok(PageResponse.from(
                jobCardService.list(status, effectiveGroup, mechanicId, query, page, size), j -> j));
    }

    @GetMapping("/suggestions")
    @PreAuthorize("hasAuthority('JOBCARD_READ')")
    public ApiResponse<JobCardService.ItemSuggestionsDto> suggestions() {
        return ApiResponse.ok(jobCardService.getSuggestions());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('JOBCARD_CREATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody JobCardService.CreateJobCardRequest req
    ) {
        return ApiResponse.ok(jobCardService.create(req, idempotencyKey));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('JOBCARD_READ')")
    public ApiResponse<JobCardService.JobCardDetailDto> get(@PathVariable UUID id) {
        return ApiResponse.ok(jobCardService.getDetail(id));
    }

    @PostMapping("/{id}/link-customer")
    @PreAuthorize("hasAuthority('JOBCARD_UPDATE') and hasAuthority('CUSTOMER_WRITE')")
    public ApiResponse<JobCardService.JobCardDetailDto> linkCustomer(
            @PathVariable UUID id,
            @Valid @RequestBody JobCardService.LinkCustomerRequest req
    ) {
        return ApiResponse.ok(jobCardService.linkCustomer(id, req));
    }

    @PostMapping("/{id}/link-vehicle")
    @PreAuthorize("hasAuthority('JOBCARD_UPDATE') and hasAuthority('VEHICLE_WRITE')")
    public ApiResponse<JobCardService.JobCardDetailDto> linkVehicle(
            @PathVariable UUID id,
            @Valid @RequestBody JobCardService.LinkVehicleRequest req
    ) {
        return ApiResponse.ok(jobCardService.linkVehicle(id, req));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> updateStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest req) {
        return ApiResponse.ok(jobCardService.transitionStatus(id, req.status(), req.remarks()));
    }

    @PatchMapping("/{id}/assign-mechanic")
    @PreAuthorize("hasAuthority('JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> assignMechanic(@PathVariable UUID id, @Valid @RequestBody AssignMechanicRequest req) {
        return ApiResponse.ok(jobCardService.assignMechanic(id, req.mechanicId()));
    }

    @PostMapping("/{id}/complaints")
    @PreAuthorize("hasAnyAuthority('JOBCARD_CREATE','JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> addComplaint(@PathVariable UUID id, @Valid @RequestBody ComplaintRequest req) {
        return ApiResponse.ok(jobCardService.addComplaint(id, req.complaintText(), req.severity()));
    }

    @PatchMapping("/{id}/complaints/{complaintId}")
    @PreAuthorize("hasAnyAuthority('JOBCARD_CREATE','JOBCARD_UPDATE','REPAIR_WRITE')")
    public ApiResponse<JobCardService.JobCardDetailDto> toggleComplaint(
            @PathVariable UUID id, @PathVariable UUID complaintId, @RequestBody ToggleCompleteRequest req) {
        return ApiResponse.ok(jobCardService.toggleComplaintComplete(id, complaintId, req.completed()));
    }

    @DeleteMapping("/{id}/complaints/{complaintId}")
    @PreAuthorize("hasAnyAuthority('JOBCARD_CREATE','JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> deleteComplaint(
            @PathVariable UUID id, @PathVariable UUID complaintId) {
        return ApiResponse.ok(jobCardService.deleteComplaint(id, complaintId));
    }

    @PostMapping("/{id}/inspections")
    @PreAuthorize("hasAuthority('DIAGNOSIS_WRITE')")
    public ApiResponse<JobCardService.JobCardDetailDto> addInspection(@PathVariable UUID id, @Valid @RequestBody InspectionRequest req) {
        return ApiResponse.ok(jobCardService.addInspection(id, req.findings(), req.checklistJson()));
    }

    @PostMapping("/{id}/diagnoses")
    @PreAuthorize("hasAuthority('DIAGNOSIS_WRITE')")
    public ApiResponse<JobCardService.JobCardDetailDto> addDiagnosis(@PathVariable UUID id, @Valid @RequestBody DiagnosisRequest req) {
        return ApiResponse.ok(jobCardService.addDiagnosis(id, req.title(), req.details(), req.confidenceStatus(), req.parentDiagnosisId()));
    }

    @PostMapping("/{id}/repairs")
    @PreAuthorize("hasAuthority('REPAIR_WRITE')")
    public ApiResponse<JobCardService.JobCardDetailDto> addRepair(@PathVariable UUID id, @Valid @RequestBody RepairRequest req) {
        return ApiResponse.ok(jobCardService.addRepair(id, req.diagnosisId(), req.description(),
                req.additionalFindings(), req.qualityCheckNotes(), req.warrantyInfo(), Boolean.TRUE.equals(req.markCompleted())));
    }

    @PostMapping("/{id}/parts")
    @PreAuthorize("hasAnyAuthority('REPAIR_WRITE','INVENTORY_WRITE','JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> issuePart(@PathVariable UUID id, @Valid @RequestBody IssuePartRequest req) {
        return ApiResponse.ok(jobCardService.issuePart(id, req.sparePartId(), req.partName(), req.quantity(), req.unitPrice()));
    }

    @PatchMapping("/{id}/parts/{partId}")
    @PreAuthorize("hasAnyAuthority('REPAIR_WRITE','INVENTORY_WRITE','JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> togglePart(
            @PathVariable UUID id, @PathVariable UUID partId, @RequestBody ToggleCompleteRequest req) {
        return ApiResponse.ok(jobCardService.togglePartComplete(id, partId, req.completed()));
    }

    @DeleteMapping("/{id}/parts/{partId}")
    @PreAuthorize("hasAnyAuthority('REPAIR_WRITE','INVENTORY_WRITE','JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> deletePart(
            @PathVariable UUID id, @PathVariable UUID partId) {
        return ApiResponse.ok(jobCardService.deletePart(id, partId));
    }

    @PostMapping("/{id}/labour")
    @PreAuthorize("hasAnyAuthority('REPAIR_WRITE','ESTIMATE_MANAGE','JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> addLabour(@PathVariable UUID id, @Valid @RequestBody LabourRequest req) {
        return ApiResponse.ok(jobCardService.addLabour(id, req.serviceId(), req.workCategory(), req.description(), req.hours(), req.unitPrice()));
    }

    @PatchMapping("/{id}/labour/{labourId}")
    @PreAuthorize("hasAnyAuthority('REPAIR_WRITE','ESTIMATE_MANAGE','JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> toggleLabour(
            @PathVariable UUID id, @PathVariable UUID labourId, @RequestBody ToggleCompleteRequest req) {
        return ApiResponse.ok(jobCardService.toggleLabourComplete(id, labourId, req.completed()));
    }

    @DeleteMapping("/{id}/labour/{labourId}")
    @PreAuthorize("hasAnyAuthority('REPAIR_WRITE','ESTIMATE_MANAGE','JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> deleteLabour(
            @PathVariable UUID id, @PathVariable UUID labourId) {
        return ApiResponse.ok(jobCardService.deleteLabour(id, labourId));
    }

    @PostMapping("/{id}/approval")
    @PreAuthorize("hasAnyAuthority('ESTIMATE_MANAGE','JOBCARD_UPDATE')")
    public ApiResponse<JobCardService.JobCardDetailDto> approval(@PathVariable UUID id, @Valid @RequestBody ApprovalRequest req) {
        return ApiResponse.ok(jobCardService.recordApproval(id, req.approved(), req.approvedByName(), req.remarks()));
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAuthority('JOBCARD_READ')")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        var detail = jobCardService.getDetail(id);
        byte[] pdf = pdfService.renderJobCardPdf(detail);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + detail.summary().jobCardNumber() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/{id}/bill-pdf")
    @PreAuthorize("hasAuthority('JOBCARD_READ')")
    public ResponseEntity<byte[]> billPdf(@PathVariable UUID id) {
        var detail = jobCardService.getDetail(id);
        byte[] pdf = pdfService.renderCustomerBillPdf(detail);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + detail.summary().jobCardNumber() + "-BILL.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    public record StatusRequest(@NotNull JobStatus status, String remarks) {}
    public record AssignMechanicRequest(@NotNull UUID mechanicId) {}
    public record ComplaintRequest(@NotBlank String complaintText, String severity) {}
    public record ToggleCompleteRequest(boolean completed) {}
    public record InspectionRequest(@NotBlank String findings, String checklistJson) {}
    public record DiagnosisRequest(@NotBlank String title, @NotBlank String details, String confidenceStatus, UUID parentDiagnosisId) {}
    public record RepairRequest(UUID diagnosisId, @NotBlank String description, String additionalFindings,
                                String qualityCheckNotes, String warrantyInfo, Boolean markCompleted) {}
    public record IssuePartRequest(UUID sparePartId, String partName, @NotNull @DecimalMin("0.001") BigDecimal quantity, BigDecimal unitPrice) {}
    public record LabourRequest(UUID serviceId, String workCategory, String description, BigDecimal hours, BigDecimal unitPrice) {}
    public record ApprovalRequest(boolean approved, String approvedByName, String remarks) {}
}
