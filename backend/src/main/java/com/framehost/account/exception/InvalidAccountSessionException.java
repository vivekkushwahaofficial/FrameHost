package com.framehost.account.exception;

// Thrown when an account session is missing, expired or revoked.
public class InvalidAccountSessionException extends RuntimeException {

    public InvalidAccountSessionException() {
        super("Your session is invalid or has expired. Please log in again.");
    }
}
