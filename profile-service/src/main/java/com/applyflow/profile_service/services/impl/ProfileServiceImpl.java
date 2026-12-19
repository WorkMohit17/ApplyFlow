package com.applyflow.profile_service.services.impl;

import com.applyflow.profile_service.dtos.request.ProfileUpdateRequest;
import com.applyflow.profile_service.dtos.response.CandidateProfileResponse;
import com.applyflow.profile_service.entities.CandidateProfileEntity;
import com.applyflow.profile_service.exceptions.BadRequestException;
import com.applyflow.profile_service.exceptions.ResourceNotFoundException;
import com.applyflow.profile_service.mappers.ProfileMapper;
import com.applyflow.profile_service.repositories.CandidateProfileRepository;
import com.applyflow.profile_service.services.ProfileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileServiceImpl implements ProfileService {

    private final CandidateProfileRepository candidateProfileRepository;
    private final ProfileMapper profileMapper;

    @Override
    @Transactional(readOnly = true)
    public CandidateProfileResponse getProfile(Long profileId) {
        CandidateProfileEntity profile =  candidateProfileRepository.findById(profileId)
                .orElseThrow(()-> new ResourceNotFoundException("Profile not found"));
        return profileMapper.toResponse(profile);
    }

    @Override
    @Transactional(readOnly = true)
    public CandidateProfileResponse getMyProfile(Long userId) {
        validateUserId(userId);
        CandidateProfileEntity profile = resolveActiveOrLatestProfile(userId);
        return profileMapper.toResponse(profile);
    }

    @Override
    @Transactional
    public CandidateProfileResponse updateMyProfile(Long userId, ProfileUpdateRequest request) {
        validateUserId(userId);
        if (request == null) {
            throw new BadRequestException("Profile update payload must not be null.");
        }

        CandidateProfileEntity profile = resolveActiveOrLatestProfile(userId);

        if (Boolean.TRUE.equals(request.getIsActive()) && !Boolean.TRUE.equals(profile.getIsActive())) {
            candidateProfileRepository.deactivateOtherProfiles(userId, profile.getId());
        }

        profileMapper.updateEntityFromRequest(request, profile);
        CandidateProfileEntity savedProfile = candidateProfileRepository.save(profile);

        log.info("Updated candidate profile id={} for userId={}", savedProfile.getId(), userId);
        return profileMapper.toResponse(savedProfile);
    }

    @Override
    @Transactional(readOnly = true)
    public CandidateProfileResponse getProfileByResumeId(Long userId, Long resumeId) {
        validateUserId(userId);
        if (resumeId == null || resumeId <= 0) {
            throw new BadRequestException("Valid resumeId is required.");
        }

        CandidateProfileEntity profile = candidateProfileRepository
                .findByResumeIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Candidate profile not found for resumeId=" + resumeId + " and userId=" + userId
                ));

        return profileMapper.toResponse(profile);
    }

    private CandidateProfileEntity resolveActiveOrLatestProfile(Long userId) {
        return candidateProfileRepository.findByUserIdAndIsActiveTrue(userId)
                .or(() -> candidateProfileRepository.findFirstByUserIdOrderByUpdatedAtDesc(userId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No candidate profile found for userId=" + userId + ". Upload a resume first."
                ));
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new BadRequestException("Valid authenticated userId is required.");
        }
    }
}