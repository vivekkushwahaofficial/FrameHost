package com.framehost.account.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.framehost.account.exception.InvalidCredentialsException;
import com.framehost.account.model.Account;
import com.framehost.account.model.AccountStatus;
import com.framehost.account.model.AuthenticatedAccountSession;
import com.framehost.account.model.IssuedAccountSession;
import com.framehost.account.repository.AccountRepository;

@ExtendWith(MockitoExtension.class)
class LoginServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private PasswordService passwordService;

    @Mock
    private AccountSessionService accountSessionService;

    @InjectMocks
    private LoginService loginService;

    private UUID accountId;
    private Account activeAccount;

    @BeforeEach
    public void setUp() {
        accountId = UUID.randomUUID();

        Instant now = Instant.now();

        activeAccount = new Account(
                accountId,
                "vivek@example.com",
                "bcrypt-hash",
                "Vivek",
                AccountStatus.ACTIVE,
                now,
                now,
                now
        );
    }

    @Test
    void shouldLoginSuccessfullyWithValidCredentials() {

        when(accountRepository.findByEmail("vivek@example.com"))
                .thenReturn(Optional.of(activeAccount));

        when(passwordService.matches("correct-password", "bcrypt-hash"))
                .thenReturn(true);

        IssuedAccountSession expectedSession
                = new IssuedAccountSession(
                        "session-token",
                        Instant.now().plusSeconds(604800)
                );

        when(accountSessionService.createSession(accountId))
                .thenReturn(expectedSession);

        AuthenticatedAccountSession result = loginService.login(
                "vivek@example.com",
                "correct-password"
        );

        assertEquals(activeAccount, result.account());
        assertEquals(expectedSession, result.session());

        verify(accountSessionService).createSession(accountId);
    }

    @Test
    void shouldRejectUnknownEmail() {

        when(accountRepository.findByEmail("unknown@example.com"))
                .thenReturn(Optional.empty());

        assertInvalidCredentials(
                () -> loginService.login(
                        "unknown@example.com",
                        "password"
                )
        );

        verifyNoInteractions(passwordService, accountSessionService);
    }

    @Test
    void shouldRejectIncorrectPassword() {

        when(accountRepository.findByEmail("vivek@example.com"))
                .thenReturn(Optional.of(activeAccount));

        when(passwordService.matches("wrong-password", "bcrypt-hash"))
                .thenReturn(false);

        assertInvalidCredentials(
                () -> loginService.login(
                        "vivek@example.com",
                        "wrong-password"
                )
        );

        verifyNoInteractions(accountSessionService);
    }

    @Test
    void shouldRejectPendingAccount() {

        Account pendingAccount = new Account(
                accountId,
                "vivek@example.com",
                "bcrypt-hash",
                "Vivek",
                AccountStatus.PENDING,
                null,
                Instant.now(),
                Instant.now()
        );

        when(accountRepository.findByEmail("vivek@example.com"))
                .thenReturn(Optional.of(pendingAccount));

        assertInvalidCredentials(
                () -> loginService.login(
                        "vivek@example.com",
                        "password"
                )
        );

        verifyNoInteractions(passwordService, accountSessionService);
    }

    @Test
    void shouldRejectDisabledAccount() {

        Account disabledAccount = new Account(
                accountId,
                "vivek@example.com",
                "bcrypt-hash",
                "Vivek",
                AccountStatus.DISABLED,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );

        when(accountRepository.findByEmail("vivek@example.com"))
                .thenReturn(Optional.of(disabledAccount));

        assertInvalidCredentials(
                () -> loginService.login(
                        "vivek@example.com",
                        "password"
                )
        );

        verifyNoInteractions(passwordService, accountSessionService);
    }

    @Test
    void shouldRejectGoogleOnlyAccount() {

        Account googleAccount = new Account(
                accountId,
                "vivek@example.com",
                null,
                "Vivek",
                AccountStatus.ACTIVE,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );

        when(accountRepository.findByEmail("vivek@example.com"))
                .thenReturn(Optional.of(googleAccount));

        assertInvalidCredentials(
                () -> loginService.login(
                        "vivek@example.com",
                        "password"
                )
        );

        verifyNoInteractions(passwordService, accountSessionService);
    }

    private void assertInvalidCredentials(Runnable loginAttempt) {

        InvalidCredentialsException exception = assertThrows(
                InvalidCredentialsException.class,
                loginAttempt::run
        );

        assertEquals(
                "Invalid email or password.",
                exception.getMessage()
        );
    }
}
