package com.vehiclecare360.common.storage;

import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

public interface StorageService {
    String store(UUID organizationId, String entityType, MultipartFile file);
    byte[] load(String storageKey);
    void delete(String storageKey);
}
