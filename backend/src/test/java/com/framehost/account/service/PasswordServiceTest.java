package com.framehost.account.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Test BCrypt password hashing and verification.
class PasswordServiceTest {

    private PasswordService passwordService;

    @BeforeEach
    public void setUp() {
        passwordService = new PasswordService();
    }

    @Test
    void shouldHashPassword() {

        String rawPassword = "FrameHostTest@123";

        String hashedPassword
                = passwordService.hashPassword(rawPassword);

        assertNotEquals(rawPassword, hashedPassword);
    }

    @Test
    void shouldMatchCorrectPassword() {

        String rawPassword = "FrameHostTest@123";

        String hashedPassword
                = passwordService.hashPassword(rawPassword);

        assertTrue(
                passwordService.matches(rawPassword, hashedPassword)
        );
    }

    @Test
    void shouldRejectIncorrectPassword() {

        String hashedPassword
                = passwordService.hashPassword("CorrectPassword@123");

        assertFalse(
                passwordService.matches(
                        "WrongPassword@123",
                        hashedPassword
                )
        );
    }

    @Test
    void shouldGenerateDifferentHashesForSamePassword() {

        String password = "FrameHostTest@123";

        String firstHash = passwordService.hashPassword(password);
        String secondHash = passwordService.hashPassword(password);

        assertNotEquals(firstHash, secondHash);
    }
}
