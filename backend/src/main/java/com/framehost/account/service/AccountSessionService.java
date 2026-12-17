package com.framehost.account.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.framehost.account.exception.InvalidAccountSessionException;
import com.framehost.account.model.Account;
import com.framehost.account.model.AccountSession;
import com.framehost.account.model.AccountStatus;
import com.framehost.account.model.IssuedAccountSession;
import com.framehost.account.repository.AccountRepository;
import com.framehost.account.repository.AccountSessionRepository;

@Service
public class AccountSessionService {

    // Generate cryptographically secure random tokens.
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    // Session lifetime: seven days.
    private static final Duration SESSION_DURATION = Duration.ofDays(7);

    // Dependencies required for account and session operations.
    private final AccountSessionRepository sessionRepository;
    private final AccountRepository accountRepository;

    // Constructor injection.
    public AccountSessionService(
            AccountSessionRepository sessionRepository,
            AccountRepository accountRepository
    ) {
        this.sessionRepository = sessionRepository;
        this.accountRepository = accountRepository;
    }

    // Creates a new authenticated account session.
    @Transactional
    public IssuedAccountSession createSession(UUID accountId) {

        // Ensure the account exists and is active.
        Account account = accountRepository.findById(accountId)
                .filter(a -> a.status() == AccountStatus.ACTIVE)
                .orElseThrow(InvalidAccountSessionException::new);

        // Generate a new random token.
        String rawToken = generateSecureToken();

        // Calculate session expiration.
        Instant expiresAt = Instant.now().plus(SESSION_DURATION);

        // Hash the token before database storage.
        String tokenHash = hashToken(rawToken);

        // Store only the hash, never the original token.
        sessionRepository.save(
                account.id(),
                tokenHash,
                expiresAt
        );

        // Return the raw token only to the caller.
        return new IssuedAccountSession(rawToken, expiresAt);
    }

    // Validates a raw session token and returns its account.
    @Transactional
    public Account validateSession(String rawToken) {

        // Reject missing or empty tokens.
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidAccountSessionException();
        }

        // Hash the received token before database lookup.
        String tokenHash = hashToken(rawToken);

        // Find the matching session.
        AccountSession session = sessionRepository
                .findByTokenHash(tokenHash)
                .orElseThrow(InvalidAccountSessionException::new);

        // Reject revoked sessions.
        if (session.revokedAt() != null) {
            throw new InvalidAccountSessionException();
        }

        // Reject expired sessions.
        if (!session.expiresAt().isAfter(Instant.now())) {
            throw new InvalidAccountSessionException();
        }

        // Confirm that the associated account still exists and is active.
        Account account = accountRepository.findById(session.accountId())
                .filter(a -> a.status() == AccountStatus.ACTIVE)
                .orElseThrow(() -> {
                    // Revoke the session if its account is no longer active.
                    sessionRepository.revokeSession(session.id());
                    return new InvalidAccountSessionException();
                });

        // Update session activity after successful validation.
        sessionRepository.updateLastUsed(session.id());

        // Return the authenticated account.
        return account;
    }

    // Revokes one session using its raw token.
    @Transactional
    public void revokeSession(String rawToken) {

        // Nothing to revoke when the token is missing.
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }

        // Hash the token before looking it up.
        String tokenHash = hashToken(rawToken);

        // Find and revoke the corresponding session.
        Optional<AccountSession> session
                = sessionRepository.findByTokenHash(tokenHash);

        session.ifPresent(s
                -> sessionRepository.revokeSession(s.id())
        );
    }

    // Revokes all active sessions belonging to an account.
    @Transactional
    public void revokeAllSessions(UUID accountId) {

        // Delegate the operation to the repository.
        sessionRepository.revokeAllSessions(accountId);
    }

    // Generates a cryptographically secure random token.
    private String generateSecureToken() {

        // Generate 32 random bytes.
        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);

        // Encode using URL-safe Base64 without padding.
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(tokenBytes);
    }

    // Converts a raw token into its SHA-256 hexadecimal hash.
    private String hashToken(String rawToken) {

        try {
            // Create the SHA-256 message digest.
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            // Hash the token bytes.
            byte[] hashedBytes = digest.digest(
                    rawToken.getBytes(StandardCharsets.UTF_8)
            );

            // Return a 64-character hexadecimal hash.
            return HexFormat.of().formatHex(hashedBytes);

        } catch (NoSuchAlgorithmException exception) {

            // SHA-256 should always be available in Java.
            throw new IllegalStateException(
                    "SHA-256 algorithm is unavailable.",
                    exception
            );
        }
    }
}
