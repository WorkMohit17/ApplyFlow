package com.applyflow.billing_service.exceptions;

public class InsufficientCreditsException extends RuntimeException {
    private final int availableCredits;
    private final int requiredCredits;

    public InsufficientCreditsException(String message, int availableCredits, int requiredCredits) {
        super(message);
        this.availableCredits = availableCredits;
        this.requiredCredits = requiredCredits;
    }
}
