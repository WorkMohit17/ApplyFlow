package com.applyflow.profile_service.services;

import com.applyflow.profile_service.dtos.response.ResumeFileDownload;
import com.applyflow.profile_service.dtos.response.ResumeStatusResponse;
import com.applyflow.profile_service.dtos.response.ResumeSummaryResponse;
import com.applyflow.profile_service.dtos.response.ResumeUploadResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ResumeService {

    ResumeUploadResponse uploadResume(Long userId, MultipartFile file);
    ResumeStatusResponse getResumeStatus(Long userId, Long resumeId);
    ResumeFileDownload downloadResumeFile(Long userId, Long resumeId);
    List<ResumeSummaryResponse> getAllResumes(Long userId);
}
