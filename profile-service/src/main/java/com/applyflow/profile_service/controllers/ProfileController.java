package com.applyflow.profile_service.controllers;

import com.applyflow.profile_service.dtos.request.ProfileUpdateRequest;
import com.applyflow.profile_service.dtos.response.CandidateProfileResponse;
import com.applyflow.profile_service.services.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/profiles")
@RequiredArgsConstructor
public class ProfileController {

    private static final String USER_ID_HEADER = "X-User-Id";

    private final ProfileService profileService;

    @GetMapping("/me")
    public ResponseEntity<CandidateProfileResponse> getMyProfile(
            @RequestHeader(USER_ID_HEADER) Long userId
    ) {
        return ResponseEntity.ok(profileService.getMyProfile(userId));
    }

    @PutMapping("/me")
    public ResponseEntity<CandidateProfileResponse> updateMyProfile(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @Valid @RequestBody ProfileUpdateRequest request
    ) {
        return ResponseEntity.ok(profileService.updateMyProfile(userId, request));
    }

    @GetMapping("/{profileId}")
    public ResponseEntity<CandidateProfileResponse> getProfileById(@PathVariable("profileId") Long profileId
    ) {
        return ResponseEntity.ok(profileService.getProfile(profileId));
    }

    @GetMapping("/resumes/{resumeId}")
    public ResponseEntity<CandidateProfileResponse> getProfileByResumeId(
            @RequestHeader(USER_ID_HEADER) Long userId,
            @PathVariable Long resumeId
    ) {
        return ResponseEntity.ok(profileService.getProfileByResumeId(userId, resumeId));
    }
}