package com.framehost.account.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.framehost.account.exception.InvalidAccountSessionException;
import com.framehost.account.model.Account;
import com.framehost.account.model.AccountSession;
import com.framehost.account.model.AccountStatus;
import com.framehost.account.model.IssuedAccountSession;
import com.framehost.account.repository.AccountRepository;
import com.framehost.account.repository.AccountSessionRepository;

@ExtendWith(MockitoExtension.class)
class AccountSessionServiceTest {

    // Mock the session repository.
    @Mock
    private AccountSessionRepository sessionRepository;

    // Mock the account repository.
    @Mock
    private AccountRepository accountRepository;

    // Inject both mocks into the service.
    @InjectMocks
    private AccountSessionService accountSessionService;

    // Reusable test account ID.
    private final UUID accountId = UUID.randomUUID();

    // Test that session creation generates and stores a token hash.
    @Test
    void createSessionShouldGenerateSecureTokenAndStoreItsHash() {

        // Arrange: return an active account.
        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(createActiveAccount()));

        // Act: create a session.
        IssuedAccountSession issued
                = accountSessionService.createSession(accountId);

        // Capture the values passed to the repository.
        ArgumentCaptor<String> hashCaptor
                = ArgumentCaptor.forClass(String.class);

        ArgumentCaptor<Instant> expiryCaptor
                = ArgumentCaptor.forClass(Instant.class);

        // Verify that the session was saved.
        verify(sessionRepository).save(
                eq(accountId),
                hashCaptor.capture(),
                expiryCaptor.capture()
        );

        // Assert: the raw token exists.
        assertNotNull(issued.rawToken());

        // Assert: the token is not stored directly.
        assertNotEquals(issued.rawToken(), hashCaptor.getValue());

        // Assert: the stored hash is a 64-character SHA-256 hash.
        assertEquals(64, hashCaptor.getValue().length());

        // Assert: the stored hash matches the raw token.
        assertEquals(
                sha256(issued.rawToken()),
                hashCaptor.getValue()
        );

        // Assert: the expiry is in the future.
        assertTrue(issued.expiresAt().isAfter(Instant.now()));

        // Assert: the same expiry was sent to the repository.
        assertEquals(
                issued.expiresAt(),
                expiryCaptor.getValue()
        );
    }

    // Test that inactive accounts cannot create sessions.
    @Test
    void createSessionShouldRejectInactiveAccount() {

        // Arrange: create a pending account.
        Account pendingAccount = new Account(
                accountId,
                "test@example.com",
                "encoded-password",
                "Test User",
                AccountStatus.PENDING,
                null,
                Instant.now(),
                Instant.now()
        );

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(pendingAccount));

        // Act and assert: session creation must fail.
        assertInvalidSession(
                () -> accountSessionService.createSession(accountId)
        );

        // Verify that no session was stored.
        verifyNoInteractions(sessionRepository);
    }

    // Test that a valid session returns its account.
    @Test
    void validateSessionShouldReturnAccountForValidToken() {

        // Arrange: prepare a raw token and its hash.
        String rawToken = "valid-test-session-token";
        String tokenHash = sha256(rawToken);

        // Create an unexpired session.
        AccountSession session = createSession(
                tokenHash,
                Instant.now().plusSeconds(3600),
                null
        );

        when(sessionRepository.findByTokenHash(tokenHash))
                .thenReturn(Optional.of(session));

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(createActiveAccount()));

        // Act: validate the session.
        Account result = accountSessionService.validateSession(rawToken);

        // Assert: the correct account is returned.
        assertEquals(accountId, result.id());

        // Verify that session activity was updated.
        verify(sessionRepository).updateLastUsed(session.id());
    }

    // Test that missing tokens are rejected.
    @Test
    void validateSessionShouldRejectMissingToken() {

        // Assert: null and blank tokens must be rejected.
        assertInvalidSession(
                () -> accountSessionService.validateSession(null)
        );

        assertInvalidSession(
                () -> accountSessionService.validateSession(" ")
        );

        // Verify that no repository lookup happened.
        verifyNoInteractions(sessionRepository);
    }

    // Test that unknown tokens are rejected.
    @Test
    void validateSessionShouldRejectUnknownToken() {

        // Arrange: token hash is not present.
        String rawToken = "unknown-token";

        when(sessionRepository.findByTokenHash(sha256(rawToken)))
                .thenReturn(Optional.empty());

        // Assert: validation must fail.
        assertInvalidSession(
                () -> accountSessionService.validateSession(rawToken)
        );
    }

    // Test that expired sessions are rejected.
    @Test
    void validateSessionShouldRejectExpiredSession() {

        // Arrange: create an expired session.
        String rawToken = "expired-token";
        String tokenHash = sha256(rawToken);

        AccountSession session = createSession(
                tokenHash,
                Instant.now().minusSeconds(60),
                null
        );

        when(sessionRepository.findByTokenHash(tokenHash))
                .thenReturn(Optional.of(session));

        // Assert: validation must fail.
        assertInvalidSession(
                () -> accountSessionService.validateSession(rawToken)
        );

        // The account does not need to be queried.
        verifyNoInteractions(accountRepository);
    }

    // Test that revoked sessions are rejected.
    @Test
    void validateSessionShouldRejectRevokedSession() {

        // Arrange: create a revoked session.
        String rawToken = "revoked-token";
        String tokenHash = sha256(rawToken);

        AccountSession session = createSession(
                tokenHash,
                Instant.now().plusSeconds(3600),
                Instant.now()
        );

        when(sessionRepository.findByTokenHash(tokenHash))
                .thenReturn(Optional.of(session));

        // Assert: validation must fail.
        assertInvalidSession(
                () -> accountSessionService.validateSession(rawToken)
        );

        // Account lookup must not happen.
        verifyNoInteractions(accountRepository);
    }

    // Test that disabled accounts cannot use existing sessions.
    @Test
    void validateSessionShouldRejectDisabledAccount() {

        // Arrange: create a valid session.
        String rawToken = "disabled-account-token";
        String tokenHash = sha256(rawToken);

        AccountSession session = createSession(
                tokenHash,
                Instant.now().plusSeconds(3600),
                null
        );

        // Create a disabled account.
        Account disabledAccount = new Account(
                accountId,
                "test@example.com",
                "encoded-password",
                "Test User",
                AccountStatus.DISABLED,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );

        when(sessionRepository.findByTokenHash(tokenHash))
                .thenReturn(Optional.of(session));

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(disabledAccount));

        // Assert: validation must fail.
        assertInvalidSession(
                () -> accountSessionService.validateSession(rawToken)
        );

        // Verify that the invalid session is revoked.
        verify(sessionRepository).revokeSession(session.id());
    }

    // Test that a session can be revoked using its raw token.
    @Test
    void revokeSessionShouldRevokeMatchingSession() {

        // Arrange: prepare a session.
        String rawToken = "token-to-revoke";
        String tokenHash = sha256(rawToken);

        AccountSession session = createSession(
                tokenHash,
                Instant.now().plusSeconds(3600),
                null
        );

        when(sessionRepository.findByTokenHash(tokenHash))
                .thenReturn(Optional.of(session));

        // Act: revoke the session.
        accountSessionService.revokeSession(rawToken);

        // Verify that the correct session was revoked.
        verify(sessionRepository).revokeSession(session.id());
    }

    // Test that revoking a missing token does nothing.
    @Test
    void revokeSessionShouldIgnoreMissingToken() {

        // Act: revoke null and blank tokens.
        accountSessionService.revokeSession(null);
        accountSessionService.revokeSession(" ");

        // Verify that no database lookup occurred.
        verifyNoInteractions(sessionRepository);
    }

    // Test that all account sessions can be revoked.
    @Test
    void revokeAllSessionsShouldDelegateToRepository() {

        // Act: revoke all sessions.
        accountSessionService.revokeAllSessions(accountId);

        // Verify the repository call.
        verify(sessionRepository).revokeAllSessions(accountId);
    }

    // Creates an active account for test scenarios.
    private Account createActiveAccount() {
        Instant now = Instant.now();

        return new Account(
                accountId,
                "test@example.com",
                "encoded-password",
                "Test User",
                AccountStatus.ACTIVE,
                now,
                now,
                now
        );
    }

    // Creates a session object for test scenarios.
    private AccountSession createSession(
            String tokenHash,
            Instant expiresAt,
            Instant revokedAt
    ) {
        return new AccountSession(
                UUID.randomUUID(),
                accountId,
                tokenHash,
                expiresAt,
                revokedAt,
                null,
                Instant.now()
        );
    }

    // Verifies that an operation throws the expected session exception.
    private void assertInvalidSession(Runnable operation) {

        InvalidAccountSessionException exception = assertThrows(
                InvalidAccountSessionException.class,
                operation::run
        );

        assertEquals(
                "Your session is invalid or has expired. Please log in again.",
                exception.getMessage()
        );
    }

    // Calculates SHA-256 for test token comparisons.
    private String sha256(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    rawToken.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
