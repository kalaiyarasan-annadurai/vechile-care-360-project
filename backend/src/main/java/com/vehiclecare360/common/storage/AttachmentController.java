package com.vehiclecare360.common.storage;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/attachments")
public class AttachmentController {
    private final DocumentAttachmentRepository attachmentRepo;
    private final StorageService storageService;

    public AttachmentController(DocumentAttachmentRepository attachmentRepo, StorageService storageService) {
        this.attachmentRepo = attachmentRepo;
        this.storageService = storageService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('JOBCARD_CREATE','JOBCARD_UPDATE','REPAIR_WRITE','EXPENSE_WRITE','VEHICLE_WRITE')")
    public ApiResponse<AttachmentResponse> upload(
            @RequestParam String entityType,
            @RequestParam UUID entityId,
            @RequestParam("file") MultipartFile file
    ) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        String key = storageService.store(orgId, entityType, file);

        DocumentAttachment att = new DocumentAttachment();
        att.setOrganizationId(orgId);
        att.setBranchId(branchId);
        att.setEntityType(entityType.toUpperCase());
        att.setEntityId(entityId);
        att.setFileName(file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload");
        att.setContentType(file.getContentType() != null ? file.getContentType() : "application/octet-stream");
        att.setFileSize(file.getSize());
        att.setStorageKey(key);
        att.setUploadedBy(TenantContext.getUserId());
        att = attachmentRepo.save(att);

        return ApiResponse.ok(AttachmentResponse.from(att));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<AttachmentResponse>> list(@RequestParam String entityType, @RequestParam UUID entityId) {
        UUID orgId = TenantContext.getOrganizationId();
        return ApiResponse.ok(attachmentRepo
                .findByOrganizationIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(orgId, entityType.toUpperCase(), entityId)
                .stream().map(AttachmentResponse::from).toList());
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> download(@PathVariable UUID id) {
        UUID orgId = TenantContext.getOrganizationId();
        DocumentAttachment att = attachmentRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found"));
        byte[] bytes = storageService.load(att.getStorageKey());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + att.getFileName().replace("\"", "") + "\"")
                .contentType(MediaType.parseMediaType(att.getContentType()))
                .body(bytes);
    }

    public record AttachmentResponse(
            UUID id, String entityType, UUID entityId, String fileName, String contentType, long fileSize, String createdAt
    ) {
        public static AttachmentResponse from(DocumentAttachment a) {
            return new AttachmentResponse(
                    a.getId(), a.getEntityType(), a.getEntityId(), a.getFileName(),
                    a.getContentType(), a.getFileSize(), a.getCreatedAt().toString()
            );
        }
    }
}
