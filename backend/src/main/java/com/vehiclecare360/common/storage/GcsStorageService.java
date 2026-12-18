package com.vehiclecare360.common.storage;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import com.vehiclecare360.common.exception.BusinessException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

@Service
@ConditionalOnProperty(name = "vc360.storage.provider", havingValue = "gcs")
public class GcsStorageService implements StorageService {
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp", "application/pdf"
    );

    private final Storage storage;
    private final String bucketName;

    public GcsStorageService(@Value("${vc360.storage.gcs-bucket}") String bucketName) {
        if (bucketName == null || bucketName.isBlank()) {
            throw new IllegalStateException("vc360.storage.gcs-bucket must be configured when storage provider is gcs");
        }
        this.storage = StorageOptions.getDefaultInstance().getService();
        this.bucketName = bucketName.trim();
    }

    @Override
    public String store(UUID organizationId, String entityType, MultipartFile file) {
        if (file.isEmpty()) {
            throw new BusinessException("EMPTY_FILE", "Uploaded file is empty", HttpStatus.BAD_REQUEST);
        }
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";
        if (!ALLOWED_TYPES.contains(contentType)) {
            throw new BusinessException("INVALID_FILE_TYPE",
                    "Only JPEG, PNG, WEBP images and PDF documents are allowed", HttpStatus.BAD_REQUEST);
        }
        String original = file.getOriginalFilename() != null ? file.getOriginalFilename() : "file";
        String ext = "";
        int dot = original.lastIndexOf('.');
        if (dot >= 0 && dot < original.length() - 1) {
            ext = original.substring(dot).replaceAll("[^a-zA-Z0-9.]", "");
        }
        String key = organizationId + "/" + entityType.toLowerCase() + "/" + UUID.randomUUID() + ext;
        try {
            BlobInfo blobInfo = BlobInfo.newBuilder(BlobId.of(bucketName, key))
                    .setContentType(contentType)
                    .build();
            storage.create(blobInfo, file.getBytes());
            return key;
        } catch (IOException ex) {
            throw new BusinessException("STORAGE_ERROR", "Failed to upload file to cloud storage", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    public byte[] load(String storageKey) {
        Blob blob = storage.get(BlobId.of(bucketName, storageKey));
        if (blob == null || !blob.exists()) {
            throw new ResourceNotFoundException("Attachment not found");
        }
        return blob.getContent();
    }

    @Override
    public void delete(String storageKey) {
        storage.delete(BlobId.of(bucketName, storageKey));
    }
}
