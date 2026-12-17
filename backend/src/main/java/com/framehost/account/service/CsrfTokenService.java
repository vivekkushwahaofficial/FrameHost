package com.framehost.account.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class CsrfTokenService {

    // Each token contains 32 bytes of cryptographic randomness.
    private static final int TOKEN_BYTES = 32;

    // HMAC-SHA256 protects token integrity.
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    // CSRF tokens expire after 30 minutes.
    private static final Duration TOKEN_LIFETIME
            = Duration.ofMinutes(30);

    // Allow a small clock difference between systems.
    private static final Duration FUTURE_CLOCK_TOLERANCE
            = Duration.ofSeconds(60);

    // SecureRandom generates unpredictable token values.
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    // Private signing secret.
    private final byte[] secret;

    // Clock makes token expiration testable.
    private final Clock clock;

    @Autowired
    public CsrfTokenService(
            @Value("${framehost.csrf.secret}") String secret
    ) {
        this(secret, Clock.systemUTC());
    }

    // Package-private constructor for deterministic tests.
    CsrfTokenService(String secret, Clock clock) {

        // Reject missing or weak signing secrets.
        if (secret == null
                || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException(
                    "CSRF signing secret must contain at least 32 bytes."
            );
        }

        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.clock = clock;
    }

    // Generate a signed CSRF token.
    public String generateToken() {

        // Generate 32 unpredictable random bytes.
        byte[] randomBytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(randomBytes);

        // Encode random bytes using URL-safe Base64.
        String nonce = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        // Record token creation time in Unix seconds.
        long timestamp = Instant.now(clock).getEpochSecond();

        // Sign the nonce and timestamp together.
        String payload = nonce + "." + timestamp;
        String signature = sign(payload);

        // Return nonce, timestamp and signature.
        return payload + "." + signature;
    }

    // Validate the CSRF cookie and request header.
    public boolean isValid(String cookieToken, String headerToken) {

        // Reject missing or empty tokens.
        if (cookieToken == null
                || headerToken == null
                || cookieToken.isBlank()
                || headerToken.isBlank()) {
            return false;
        }

        // Cookie and header values must match exactly.
        if (!MessageDigest.isEqual(
                cookieToken.getBytes(StandardCharsets.UTF_8),
                headerToken.getBytes(StandardCharsets.UTF_8))) {
            return false;
        }

        // Split token into nonce, timestamp and signature.
        String[] parts = cookieToken.split("\\.", -1);

        if (parts.length != 3) {
            return false;
        }

        try {
            // Decode the random nonce.
            byte[] nonceBytes = Base64.getUrlDecoder()
                    .decode(parts[0]);

            // Parse token creation time.
            long timestamp = Long.parseLong(parts[1]);

            // Decode supplied signature.
            byte[] suppliedSignature = Base64.getUrlDecoder()
                    .decode(parts[2]);

            // Validate expected nonce and signature lengths.
            if (nonceBytes.length != TOKEN_BYTES
                    || suppliedSignature.length != 32) {
                return false;
            }

            // Reject timestamps too far in the future.
            Instant issuedAt = Instant.ofEpochSecond(timestamp);
            Instant now = Instant.now(clock);

            if (issuedAt.isAfter(now.plus(FUTURE_CLOCK_TOLERANCE))) {
                return false;
            }

            // Reject expired tokens.
            if (!issuedAt.plus(TOKEN_LIFETIME).isAfter(now)) {
                return false;
            }

            // Reconstruct the signed payload.
            String payload = parts[0] + "." + parts[1];

            // Calculate expected signature.
            byte[] expectedSignature = Base64.getUrlDecoder()
                    .decode(sign(payload));

            // Compare signatures in constant time.
            return MessageDigest.isEqual(
                    expectedSignature,
                    suppliedSignature
            );

        } catch (IllegalArgumentException | DateTimeException exception) {
            // Reject malformed Base64, timestamps and numeric values.
            return false;
        }
    }

    // Generate an HMAC-SHA256 signature.
    private String sign(String payload) {

        try {
            // Create a fresh MAC instance.
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);

            // Initialize with the private signing secret.
            SecretKeySpec key = new SecretKeySpec(
                    secret,
                    HMAC_ALGORITHM
            );

            mac.init(key);

            // Calculate signature over the complete payload.
            byte[] signature = mac.doFinal(
                    payload.getBytes(StandardCharsets.UTF_8)
            );

            // Return URL-safe Base64 signature.
            return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(signature);

        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException(
                    "Unable to generate CSRF token signature.",
                    exception
            );
        }
    }
}
