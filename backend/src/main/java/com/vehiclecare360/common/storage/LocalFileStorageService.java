package com.vehiclecare360.common.storage;

import com.vehiclecare360.common.exception.BusinessException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.UUID;

@Service
@ConditionalOnProperty(name = "vc360.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageService implements StorageService {
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp", "application/pdf"
    );

    private final Path rootDir;

    public LocalFileStorageService(@Value("${vc360.storage.local-dir:./uploads}") String localDir) {
        this.rootDir = Paths.get(localDir).toAbsolutePath().normalize();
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
        Path target = rootDir.resolve(key).normalize();
        if (!target.startsWith(rootDir)) {
            throw new BusinessException("INVALID_PATH", "Invalid storage path", HttpStatus.BAD_REQUEST);
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, file.getBytes());
            return key;
        } catch (IOException ex) {
            throw new BusinessException("STORAGE_ERROR", "Failed to save uploaded file", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    public byte[] load(String storageKey) {
        Path target = rootDir.resolve(storageKey).normalize();
        if (!target.startsWith(rootDir) || !Files.exists(target)) {
            throw new ResourceNotFoundException("Attachment not found");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new BusinessException("STORAGE_ERROR", "Failed to read attachment", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path target = rootDir.resolve(storageKey).normalize();
        if (target.startsWith(rootDir)) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
            }
        }
    }
}
