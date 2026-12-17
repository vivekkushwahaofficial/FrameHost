package com.framehost.account.exception;

// Does not reveal why authentication failed.
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid email or password.");
    }
}
