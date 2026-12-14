package com.applyflow.profile_service.controllers;

import com.applyflow.profile_service.dtos.response.ResumeFileDownload;
import com.applyflow.profile_service.dtos.response.ResumeStatusResponse;
import com.applyflow.profile_service.dtos.response.ResumeSummaryResponse;
import com.applyflow.profile_service.dtos.response.ResumeUploadResponse;
import com.applyflow.profile_service.services.ResumeService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/resumes")
@RequiredArgsConstructor
public class ResumeController {

    private static final String USER_ID_HEADER = "X-User-Id";

    private final ResumeService resumeService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResumeUploadResponse> uploadResume(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @RequestPart("file") MultipartFile file
    ) {
        ResumeUploadResponse response = resumeService.uploadResume(userId, file);
        HttpStatus status = response.isDeduplicated() ? HttpStatus.OK : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping
    public ResponseEntity<List<ResumeSummaryResponse>> getAllResumes(
            @RequestHeader(USER_ID_HEADER) Long userId
    ) {
        return ResponseEntity.ok(resumeService.getAllResumes(userId));
    }

    @GetMapping("/{resumeId}/status")
    public ResponseEntity<ResumeStatusResponse> getResumeStatus(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long resumeId
    ) {
        return ResponseEntity.ok(resumeService.getResumeStatus(userId, resumeId));
    }

    @GetMapping("/{resumeId}/download")
    public ResponseEntity<Resource> downloadResumeFile(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long resumeId
    ) {
        ResumeFileDownload download = resumeService.downloadResumeFile(userId, resumeId);

        MediaType mediaType = (download.getContentType() != null && !download.getContentType().isBlank())
                ? MediaType.parseMediaType(download.getContentType())
                : MediaType.APPLICATION_OCTET_STREAM;

        String fileName = (download.getFileName() != null && !download.getFileName().isBlank())
                ? download.getFileName()
                : "resume";

        ContentDisposition contentDisposition = ContentDisposition.attachment()
                .filename(fileName, StandardCharsets.UTF_8)
                .build();

        ResponseEntity.BodyBuilder responseBuilder = ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                .header("X-Content-Type-Options", "nosniff");

        if (download.getFileSize() != null && download.getFileSize() >= 0) {
            responseBuilder.contentLength(download.getFileSize());
        }

        return responseBuilder.body(download.getResource());
    }
}