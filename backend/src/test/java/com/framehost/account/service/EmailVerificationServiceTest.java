package com.framehost.account.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.framehost.account.exception.InvalidVerificationTokenException;
import com.framehost.account.model.Account;
import com.framehost.account.model.AccountStatus;
import com.framehost.account.model.EmailVerificationToken;
import com.framehost.account.repository.AccountRepository;
import com.framehost.account.repository.EmailVerificationTokenRepository;
import com.framehost.email.service.EmailService;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private EmailVerificationTokenRepository tokenRepository;

    @Mock
    private EmailService emailService;

    private EmailVerificationService verificationService;

    private UUID accountId;
    private UUID tokenId;

    private Account pendingAccount;
    private Account activeAccount;
    private EmailVerificationToken verificationToken;

    private static final String RAW_TOKEN = "test-verification-token";

    @BeforeEach
    public void setUp() {

        verificationService = new EmailVerificationService(
                accountRepository,
                tokenRepository,
                emailService,
                "http://localhost:5173"
        );

        accountId = UUID.randomUUID();
        tokenId = UUID.randomUUID();

        pendingAccount = new Account(
                accountId,
                "vivek@example.com",
                "hashed-password",
                "Vivek",
                AccountStatus.PENDING,
                null,
                Instant.now(),
                Instant.now()
        );

        activeAccount = new Account(
                accountId,
                "vivek@example.com",
                "hashed-password",
                "Vivek",
                AccountStatus.ACTIVE,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );

        verificationToken = new EmailVerificationToken(
                tokenId,
                accountId,
                hashToken(RAW_TOKEN),
                Instant.now().plusSeconds(1800),
                null,
                Instant.now()
        );
    }

    @Test
    void shouldSendVerificationEmailForPendingAccount() {

        verificationService.sendVerificationEmail(pendingAccount);

        verify(tokenRepository).invalidateUnusedTokens(accountId);

        verify(tokenRepository).save(
                eq(accountId),
                anyString(),
                any(Instant.class)
        );

        verify(emailService).sendVerificationEmail(
                eq("vivek@example.com"),
                eq("Vivek"),
                contains("/verify-email?token=")
        );
    }

    @Test
    void shouldRejectEmailForNonPendingAccount() {

        assertThrowsAndVerify(
                IllegalStateException.class,
                () -> verificationService.sendVerificationEmail(activeAccount)
        );

        verifyNoInteractions(tokenRepository, emailService);
    }

    @Test
    void shouldSuccessfullyVerifyEmail() {

        when(tokenRepository.findByTokenHash(hashToken(RAW_TOKEN)))
                .thenReturn(Optional.of(verificationToken));

        when(tokenRepository.consumeToken(tokenId))
                .thenReturn(true);

        when(accountRepository.activatePendingAccount(accountId))
                .thenReturn(true);

        assertDoesNotThrow(
                () -> verificationService.verifyEmail(RAW_TOKEN)
        );

        verify(tokenRepository).consumeToken(tokenId);
        verify(accountRepository).activatePendingAccount(accountId);
    }

    @Test
    void shouldRejectNullOrBlankToken() {

        assertThrowsAndVerify(
                InvalidVerificationTokenException.class,
                () -> verificationService.verifyEmail(null)
        );

        assertThrowsAndVerify(
                InvalidVerificationTokenException.class,
                () -> verificationService.verifyEmail("   ")
        );

        verifyNoInteractions(tokenRepository, accountRepository);
    }

    @Test
    void shouldRejectUnknownToken() {

        when(tokenRepository.findByTokenHash(hashToken(RAW_TOKEN)))
                .thenReturn(Optional.empty());

        assertThrowsAndVerify(
                InvalidVerificationTokenException.class,
                () -> verificationService.verifyEmail(RAW_TOKEN)
        );

        verify(tokenRepository, never()).consumeToken(any(UUID.class));
        verifyNoInteractions(accountRepository);
    }

    @Test
    void shouldAcceptAlreadyConsumedTokenWhenAccountIsActive() {

        EmailVerificationToken consumedToken = createConsumedToken();

        when(tokenRepository.findByTokenHash(hashToken(RAW_TOKEN)))
                .thenReturn(Optional.of(consumedToken));

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(activeAccount));

        assertDoesNotThrow(
                () -> verificationService.verifyEmail(RAW_TOKEN)
        );

        verify(accountRepository).findById(accountId);
        verify(tokenRepository, never()).consumeToken(any(UUID.class));
        verify(accountRepository, never()).activatePendingAccount(any(UUID.class));
    }

    @Test
    void shouldRejectAlreadyConsumedTokenWhenAccountIsPending() {

        EmailVerificationToken consumedToken = createConsumedToken();

        when(tokenRepository.findByTokenHash(hashToken(RAW_TOKEN)))
                .thenReturn(Optional.of(consumedToken));

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(pendingAccount));

        assertThrowsAndVerify(
                InvalidVerificationTokenException.class,
                () -> verificationService.verifyEmail(RAW_TOKEN)
        );

        verify(accountRepository).findById(accountId);
        verify(tokenRepository, never()).consumeToken(any(UUID.class));
        verify(accountRepository, never()).activatePendingAccount(any(UUID.class));
    }

    @Test
    void shouldRejectExpiredOrUnconsumableToken() {

        when(tokenRepository.findByTokenHash(hashToken(RAW_TOKEN)))
                .thenReturn(Optional.of(verificationToken));

        when(tokenRepository.consumeToken(tokenId))
                .thenReturn(false);

        assertThrowsAndVerify(
                InvalidVerificationTokenException.class,
                () -> verificationService.verifyEmail(RAW_TOKEN)
        );

        verify(accountRepository, never()).activatePendingAccount(any(UUID.class));
    }

    @Test
    void shouldRejectVerificationWhenAccountCannotBeActivated() {

        when(tokenRepository.findByTokenHash(hashToken(RAW_TOKEN)))
                .thenReturn(Optional.of(verificationToken));

        when(tokenRepository.consumeToken(tokenId))
                .thenReturn(true);

        when(accountRepository.activatePendingAccount(accountId))
                .thenReturn(false);

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(pendingAccount));

        assertThrowsAndVerify(
                InvalidVerificationTokenException.class,
                () -> verificationService.verifyEmail(RAW_TOKEN)
        );

        verify(tokenRepository).consumeToken(tokenId);
        verify(accountRepository).activatePendingAccount(accountId);
        verify(accountRepository).findById(accountId);
    }

    @Test
    void shouldAcceptConcurrentVerificationWhenAnotherRequestActivatedAccount() {

        EmailVerificationToken consumedToken = createConsumedToken();

        when(tokenRepository.findByTokenHash(hashToken(RAW_TOKEN)))
                .thenReturn(Optional.of(verificationToken))
                .thenReturn(Optional.of(consumedToken));

        when(tokenRepository.consumeToken(tokenId))
                .thenReturn(false);

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(activeAccount));

        assertDoesNotThrow(
                () -> verificationService.verifyEmail(RAW_TOKEN)
        );

        verify(tokenRepository).consumeToken(tokenId);
        verify(accountRepository).findById(accountId);
        verify(accountRepository, never()).activatePendingAccount(any(UUID.class));
    }

    private EmailVerificationToken createConsumedToken() {

        return new EmailVerificationToken(
                tokenId,
                accountId,
                hashToken(RAW_TOKEN),
                Instant.now().plusSeconds(1800),
                Instant.now(),
                Instant.now()
        );
    }

    private <T extends Throwable> void assertThrowsAndVerify(
            Class<T> expectedType,
            Executable executable
    ) {

        T exception = assertThrows(expectedType, executable);

        assertEquals(
                expectedType,
                exception.getClass(),
                "Unexpected exception type."
        );
    }

    private String hashToken(String rawToken) {

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    rawToken.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "SHA-256 algorithm is unavailable.",
                    exception
            );
        }
    }
}
