package com.applyflow.profile_service.storage;

import com.applyflow.profile_service.config.MinioProperties;
import com.applyflow.profile_service.exceptions.FileStorageException;
import io.minio.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class MinioStorageService implements FileStorageService {

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private final MinioClient minioClient;
    private final MinioProperties minioProperties;

    private volatile boolean bucketVerified = false;

    @Override
    public String upload(MultipartFile file, String storageKey) {
        if (file == null || file.isEmpty()) {
            throw new FileStorageException("Cannot upload null or empty file to object storage");
        }
        if (storageKey == null || storageKey.isBlank()) {
            throw new FileStorageException("Storage key must not be blank");
        }

        ensureBucketExists();

        String bucketName = minioProperties.getBucketName();
        String contentType = file.getContentType() != null ? file.getContentType() : DEFAULT_CONTENT_TYPE;

        try (InputStream inputStream = file.getInputStream()) {
            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucketName)
                            .object(storageKey)
                            .stream(inputStream, file.getSize(), (long) -1)
                            .contentType(contentType)
                            .build()
            );
            log.info("Uploaded object '{}' to bucket '{}'", storageKey, bucketName);
            return storageKey;
        } catch (Exception e) {
            throw new FileStorageException(
                    String.format("Failed to upload object '%s' to bucket '%s'", storageKey, bucketName), e
            );
        }
    }

    @Override
    public void delete(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new FileStorageException("Storage key must not be blank for deletion");
        }

        String bucketName = minioProperties.getBucketName();
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(bucketName)
                            .object(storageKey)
                            .build()
            );
            log.info("Deleted object '{}' from bucket '{}'", storageKey, bucketName);
        } catch (Exception e) {
            throw new FileStorageException(
                    String.format("Failed to delete object '%s' from bucket '%s'", storageKey, bucketName), e
            );
        }
    }

    @Override
    public InputStream download(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new FileStorageException("Storage key must not be blank for download");
        }

        String bucketName = minioProperties.getBucketName();
        try {
            return minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(bucketName)
                            .object(storageKey)
                            .build()
            );
        } catch (Exception e) {
            throw new FileStorageException(
                    String.format("Failed to download object '%s' from bucket '%s'", storageKey, bucketName), e
            );
        }
    }

    private void ensureBucketExists() {
        if (bucketVerified) {
            return;
        }
        synchronized (this) {
            if (bucketVerified) {
                return;
            }
            String bucketName = minioProperties.getBucketName();
            try {
                boolean exists = minioClient.bucketExists(
                        BucketExistsArgs.builder()
                                .bucket(bucketName)
                                .build()
                );
                if (!exists) {
                    minioClient.makeBucket(
                            MakeBucketArgs.builder()
                                    .bucket(bucketName)
                                    .build()
                    );
                    log.info("Created MinIO bucket '{}'", bucketName);
                }
                bucketVerified = true;
            } catch (Exception e) {
                throw new FileStorageException(
                        String.format("Failed to verify or create MinIO bucket '%s'", bucketName), e
                );
            }
        }
    }

}
