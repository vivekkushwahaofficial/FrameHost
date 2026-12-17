package com.framehost.email.service;

// Define the email operations available to FrameHost.
public interface EmailService {

    // Send an account verification email.
    void sendVerificationEmail(
            String recipient,
            String displayName,
            String verificationUrl
    );
}
