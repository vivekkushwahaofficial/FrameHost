package com.framehost.account.exception;

// Raised when an email verification token is invalid,
// expired, already used, or cannot activate an account.
public class InvalidVerificationTokenException extends RuntimeException {

    public InvalidVerificationTokenException() {
        super("The verification link is invalid or has expired.");
    }
}
