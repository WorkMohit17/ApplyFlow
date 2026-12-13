package com.applyflow.profile_service.exceptions;

import lombok.Getter;

@Getter
public class DuplicateResumeException extends RuntimeException {
    private final Long existingResumeId;

    public DuplicateResumeException(String message, Long existingResumeId) {
        super(message);
        this.existingResumeId = existingResumeId;
    }
}