package com.applyflow.billing_service.exceptions;

import lombok.Getter;

@Getter
public class InsufficientCreditsException extends RuntimeException {
    private final long availableCredits;
    private final long requiredCredits;

    public InsufficientCreditsException(String message, long availableCredits, long requiredCredits) {
        super(message);
        this.availableCredits = availableCredits;
        this.requiredCredits = requiredCredits;
    }
}