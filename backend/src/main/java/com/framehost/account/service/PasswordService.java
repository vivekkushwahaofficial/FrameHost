package com.framehost.account.service;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

// Handles secure password hashing and verification.
@Service
public class PasswordService {

    // BCrypt encoder for secure password storage.
    private final PasswordEncoder passwordEncoder
            = new BCryptPasswordEncoder(12);

    // Convert a plain password into a BCrypt hash.
    public String hashPassword(String rawPassword) {
        return passwordEncoder.encode(rawPassword);
    }

    // Verify a password against its stored BCrypt hash.
    public boolean matches(
            String rawPassword,
            String encodedPassword
    ) {
        return passwordEncoder.matches(
                rawPassword,
                encodedPassword
        );
    }
}
