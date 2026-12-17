package com.framehost.account.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CsrfTokenServiceTest {

    private static final String TEST_SECRET
            = "test-only-secret-with-at-least-32-bytes";

    private static final Instant TEST_TIME
            = Instant.parse("2026-12-17T12:00:00Z");

    private CsrfTokenService csrfTokenService;

    @BeforeEach
    public void setUp() {
        csrfTokenService = new CsrfTokenService(
                TEST_SECRET,
                Clock.fixed(TEST_TIME, ZoneOffset.UTC)
        );
    }

    @Test
    void shouldGenerateValidToken() {
        String token = csrfTokenService.generateToken();

        assertNotNull(token);
        assertFalse(token.isBlank());
        assertTrue(csrfTokenService.isValid(token, token));
    }

    @Test
    void shouldGenerateDifferentTokens() {
        String firstToken = csrfTokenService.generateToken();
        String secondToken = csrfTokenService.generateToken();

        assertNotEquals(firstToken, secondToken);
    }

    @Test
    void shouldRejectMissingCookieToken() {
        String token = csrfTokenService.generateToken();

        assertFalse(csrfTokenService.isValid(null, token));
    }

    @Test
    void shouldRejectMissingHeaderToken() {
        String token = csrfTokenService.generateToken();

        assertFalse(csrfTokenService.isValid(token, null));
    }

    @Test
    void shouldRejectDifferentCookieAndHeaderTokens() {
        String firstToken = csrfTokenService.generateToken();
        String secondToken = csrfTokenService.generateToken();

        assertFalse(
                csrfTokenService.isValid(firstToken, secondToken)
        );
    }

    @Test
    void shouldRejectTamperedToken() {
        String token = csrfTokenService.generateToken();
        String tamperedToken = token + "invalid";

        assertFalse(
                csrfTokenService.isValid(tamperedToken, tamperedToken)
        );
    }

    @Test
    void shouldRejectMalformedToken() {
        assertFalse(
                csrfTokenService.isValid("invalid-token", "invalid-token")
        );
    }

    @Test
    void shouldRejectBlankTokens() {
        assertFalse(csrfTokenService.isValid("", ""));
        assertFalse(csrfTokenService.isValid(" ", " "));
    }

    @Test
    void shouldRejectWeakSigningSecret() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new CsrfTokenService(
                        "short-secret",
                        Clock.systemUTC()
                )
        );

        assertEquals(
                "CSRF signing secret must contain at least 32 bytes.",
                exception.getMessage()
        );
    }

    @Test
    void shouldRejectExpiredToken() {
        // Generate token at the initial time.
        String token = csrfTokenService.generateToken();

        // Validate it 31 minutes later.
        CsrfTokenService laterService = new CsrfTokenService(
                TEST_SECRET,
                Clock.fixed(
                        TEST_TIME.plusSeconds(31 * 60),
                        ZoneOffset.UTC
                )
        );

        assertFalse(laterService.isValid(token, token));
    }

    @Test
    void shouldRejectFutureDatedToken() {
        // Generate a token 5 minutes in the future.
        CsrfTokenService futureService = new CsrfTokenService(
                TEST_SECRET,
                Clock.fixed(
                        TEST_TIME.plusSeconds(5 * 60),
                        ZoneOffset.UTC
                )
        );

        String token = futureService.generateToken();

        assertFalse(csrfTokenService.isValid(token, token));
    }

    @Test
    void shouldRejectTamperedTimestamp() {
        String token = csrfTokenService.generateToken();

        String[] parts = token.split("\\.");

        // Change the timestamp without changing the signature.
        String tamperedToken = parts[0]
                + "."
                + (Long.parseLong(parts[1]) + 1)
                + "."
                + parts[2];

        assertFalse(
                csrfTokenService.isValid(tamperedToken, tamperedToken)
        );
    }

    @Test
    void shouldRejectOutOfRangeTimestamp() {
        String token = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA."
                + "999999999999999999999999999999."
                + "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";

        assertFalse(csrfTokenService.isValid(token, token));
    }
}
