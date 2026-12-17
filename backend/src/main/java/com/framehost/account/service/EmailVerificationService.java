package com.framehost.account.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.framehost.account.exception.InvalidVerificationTokenException;
import com.framehost.account.model.Account;
import com.framehost.account.model.AccountStatus;
import com.framehost.account.model.EmailVerificationToken;
import com.framehost.account.repository.AccountRepository;
import com.framehost.account.repository.EmailVerificationTokenRepository;
import com.framehost.email.service.EmailService;

@Service
public class EmailVerificationService {

    private static final int TOKEN_BYTES = 32;
    private static final long TOKEN_EXPIRY_MINUTES = 30;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final EmailVerificationTokenRepository tokenRepository;
    private final EmailService emailService;
    private final String frontendBaseUrl;

    public EmailVerificationService(
            AccountRepository accountRepository,
            EmailVerificationTokenRepository tokenRepository,
            EmailService emailService,
            @Value("${framehost.frontend.base-url:http://localhost:5173}") String frontendBaseUrl
    ) {
        this.accountRepository = accountRepository;
        this.tokenRepository = tokenRepository;
        this.emailService = emailService;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
    }

    // Generate and email a verification link for a pending account.
    @Transactional
    public void sendVerificationEmail(Account account) {

        if (account.status() != AccountStatus.PENDING) {
            throw new IllegalStateException(
                    "Only pending accounts can receive verification emails."
            );
        }

        // Invalidate previously issued verification tokens.
        tokenRepository.invalidateUnusedTokens(account.id());

        // Generate a cryptographically secure random token.
        String rawToken = generateSecureToken();

        // Store only the SHA-256 hash of the token.
        String tokenHash = hashToken(rawToken);

        // Set the token expiration time.
        Instant expiresAt = Instant.now()
                .plus(TOKEN_EXPIRY_MINUTES, ChronoUnit.MINUTES);

        // Persist the hashed token.
        tokenRepository.save(account.id(), tokenHash, expiresAt);

        // Build the frontend verification URL.
        String verificationUrl = frontendBaseUrl
                + "/verify-email?token=" + rawToken;

        // Send the verification email.
        emailService.sendVerificationEmail(
                account.email(),
                account.displayName(),
                verificationUrl
        );
    }

    // Verify a token and activate its associated account.
    @Transactional
    public void verifyEmail(String rawToken) {

        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidVerificationTokenException();
        }

        // Hash the supplied token before database lookup.
        String tokenHash = hashToken(rawToken);

        // Find the token using its hash.
        EmailVerificationToken token = tokenRepository
                .findByTokenHash(tokenHash)
                .orElseThrow(InvalidVerificationTokenException::new);

        // Handle a previously consumed token.
        // Return success only when its associated account is already ACTIVE.
        if (token.consumedAt() != null) {

            if (isAccountActive(token.accountId())) {
                return;
            }

            throw new InvalidVerificationTokenException();
        }

        // Consume the token only if it is still valid.
        // The repository also checks expiry using database time.
        if (!tokenRepository.consumeToken(token.id())) {

            // Another request may have consumed the token concurrently.
            // Reload it to check the latest committed database state.
            EmailVerificationToken latestToken = tokenRepository
                    .findByTokenHash(tokenHash)
                    .orElseThrow(InvalidVerificationTokenException::new);

            if (latestToken.consumedAt() != null
                    && isAccountActive(latestToken.accountId())) {
                return;
            }

            throw new InvalidVerificationTokenException();
        }

        // Activate only a pending account.
        boolean activated = accountRepository.activatePendingAccount(
                token.accountId()
        );

        if (!activated) {

            // Another valid verification request may have activated it.
            if (isAccountActive(token.accountId())) {
                return;
            }

            throw new InvalidVerificationTokenException();
        }
    }

    // Check whether an account is already active.
    private boolean isAccountActive(UUID accountId) {

        return accountRepository.findById(accountId)
                .map(account -> account.status() == AccountStatus.ACTIVE)
                .orElse(false);
    }

    // Generate a 256-bit URL-safe random token.
    private String generateSecureToken() {

        byte[] tokenBytes = new byte[TOKEN_BYTES];

        SECURE_RANDOM.nextBytes(tokenBytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(tokenBytes);
    }

    // Convert the raw token into a SHA-256 hexadecimal hash.
    private String hashToken(String rawToken) {

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hashBytes = digest.digest(
                    rawToken.getBytes(java.nio.charset.StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hashBytes);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "SHA-256 is not available.",
                    exception
            );
        }
    }
}
