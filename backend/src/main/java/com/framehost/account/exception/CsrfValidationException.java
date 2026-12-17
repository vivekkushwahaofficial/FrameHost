package com.framehost.account.exception;

// Represents a failed CSRF or request-origin security check.
public class CsrfValidationException extends RuntimeException {

    public CsrfValidationException() {
        super("CSRF validation failed.");
    }
}
