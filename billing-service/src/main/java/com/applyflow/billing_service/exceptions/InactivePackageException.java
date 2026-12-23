package com.applyflow.billing_service.exceptions;

public class InactivePackageException extends RuntimeException {
    public InactivePackageException(String message) {
        super(message);
    }
}
