package com.applyflow.profile_service.services;

import com.applyflow.profile_service.dtos.request.ProfileUpdateRequest;
import com.applyflow.profile_service.dtos.response.CandidateProfileResponse;

public interface ProfileService {

    CandidateProfileResponse getProfile(Long profileId);
    CandidateProfileResponse getMyProfile(Long userId);
    CandidateProfileResponse updateMyProfile(Long userId, ProfileUpdateRequest request);
    CandidateProfileResponse getProfileByResumeId(Long userId, Long resumeId);
}
