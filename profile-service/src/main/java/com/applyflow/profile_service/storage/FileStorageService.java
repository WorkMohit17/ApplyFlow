package com.applyflow.profile_service.storage;

import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;

public interface FileStorageService {

    String upload(MultipartFile file, String storageKey);
    void delete(String storageKey);
    InputStream download(String storageKey);
}
