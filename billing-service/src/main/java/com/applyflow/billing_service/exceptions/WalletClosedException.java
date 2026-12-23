package com.applyflow.billing_service.exceptions;

public class WalletClosedException extends RuntimeException {
    public WalletClosedException(String message) {
        super(message);
    }
}
