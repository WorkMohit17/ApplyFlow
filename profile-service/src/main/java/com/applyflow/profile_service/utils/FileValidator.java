package com.applyflow.profile_service.utils;

import com.applyflow.profile_service.exceptions.InvalidFileException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class FileValidator {

    private static final String PDF_EXT = "pdf";
    private static final String DOCX_EXT = "docx";

    private static final String PDF_MIME = "application/pdf";
    private static final String DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private static final Map<String, Set<String>> ALLOWED_MIME_BY_EXTENSION = Map.of(
            PDF_EXT, Set.of(PDF_MIME),
            DOCX_EXT, Set.of(DOCX_MIME)
    );

    private static final byte[] PDF_MAGIC_BYTES = {0x25, 0x50, 0x44, 0x46, 0x2D};
    private static final byte[] DOCX_MAGIC_BYTES = {0x50, 0x4B, 0x03, 0x04};

    private final long maxFileSizeBytes;

    public FileValidator(@Value("${spring.servlet.multipart.max-file-size}") DataSize maxFileSize) {
        this.maxFileSizeBytes = maxFileSize.toBytes();
    }

    public void validate(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new InvalidFileException("Uploaded file must not be empty");
        }

        if (file.getSize() > maxFileSizeBytes) {
            throw new InvalidFileException(
                    String.format("File size (%d bytes) exceeds maximum allowed limit (%d bytes)",
                            file.getSize(), maxFileSizeBytes)
            );
        }

        String extension = extractNormalizedExtension(file.getOriginalFilename());
        Set<String> allowedMimes = ALLOWED_MIME_BY_EXTENSION.get(extension);
        if (allowedMimes == null) {
            throw new InvalidFileException("Unsupported file extension. Only PDF and DOCX files are allowed");
        }

        String contentType = file.getContentType();
        if (contentType == null || !allowedMimes.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new InvalidFileException(
                    String.format("Invalid MIME type '%s' for .%s file", contentType, extension)
            );
        }

        validateMagicBytes(file, extension);
    }

    public String extractNormalizedExtension(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new InvalidFileException("File name must not be blank");
        }

        int lastDotIndex = originalFilename.lastIndexOf('.');
        if (lastDotIndex <= 0 || lastDotIndex == originalFilename.length() - 1) {
            throw new InvalidFileException("File must have a valid extension (.pdf or .docx)");
        }

        return originalFilename.substring(lastDotIndex + 1).toLowerCase(Locale.ROOT);
    }

    private void validateMagicBytes(MultipartFile file, String extension) {
        byte[] expectedSignature = PDF_EXT.equals(extension) ? PDF_MAGIC_BYTES : DOCX_MAGIC_BYTES;
        byte[] header = new byte[expectedSignature.length];

        try (InputStream inputStream = file.getInputStream()) {
            int bytesRead = inputStream.readNBytes(header, 0, expectedSignature.length);
            if (bytesRead < expectedSignature.length) {
                throw new InvalidFileException("File is truncated or corrupted");
            }

            for (int i = 0; i < expectedSignature.length; i++) {
                if (header[i] != expectedSignature[i]) {
                    throw new InvalidFileException(
                            String.format("File content does not match expected .%s format", extension)
                    );
                }
            }
        } catch (IOException e) {
            throw new InvalidFileException("Unable to read uploaded file stream");
        }
    }
}