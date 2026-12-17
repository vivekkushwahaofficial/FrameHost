package com.framehost.account.service;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.anyString;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.framehost.account.dto.RegisterRequest;
import com.framehost.account.dto.RegisterResponse;
import com.framehost.account.exception.AccountAlreadyExistsException;
import com.framehost.account.model.Account;
import com.framehost.account.model.AccountStatus;
import com.framehost.account.repository.AccountRepository;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private PasswordService passwordService;

    @Mock
    private EmailVerificationService emailVerificationService;

    @InjectMocks
    private RegistrationService registrationService;

    private RegisterRequest request;

    @BeforeEach
    void setUp() {
        request = new RegisterRequest(
                "Vivek",
                "  VIVEK@example.com  ",
                "StrongPassword123!"
        );
    }

    @Test
    void shouldRegisterPendingAccountSuccessfully() {

        UUID accountId = UUID.randomUUID();

        Account account = new Account(
                accountId,
                "vivek@example.com",
                "hashed-password",
                "Vivek",
                AccountStatus.PENDING,
                null,
                Instant.now(),
                Instant.now()
        );

        when(accountRepository.existsByEmail("vivek@example.com"))
                .thenReturn(false);

        when(passwordService.hashPassword("StrongPassword123!"))
                .thenReturn("hashed-password");

        when(accountRepository.insertPendingAccount(
                "vivek@example.com",
                "hashed-password",
                "Vivek"
        )).thenReturn(account);

        RegisterResponse response = registrationService.register(request);

        assertEquals(accountId, response.accountId());
        assertEquals("vivek@example.com", response.email());
        assertEquals("PENDING", response.status());

        verify(emailVerificationService).sendVerificationEmail(account);
    }

    @Test
    void shouldRejectAlreadyRegisteredEmail() {

        when(accountRepository.existsByEmail("vivek@example.com"))
                .thenReturn(true);

        assertThrows(
                AccountAlreadyExistsException.class,
                () -> registrationService.register(request)
        );

        verifyNoInteractions(passwordService);
        verifyNoInteractions(emailVerificationService);

        verify(accountRepository, never())
                .insertPendingAccount(anyString(), anyString(), anyString());
    }

    @Test
    void shouldPropagateEmailDeliveryFailure() {

        UUID accountId = UUID.randomUUID();

        Account account = new Account(
                accountId,
                "vivek@example.com",
                "hashed-password",
                "Vivek",
                AccountStatus.PENDING,
                null,
                Instant.now(),
                Instant.now()
        );

        when(accountRepository.existsByEmail("vivek@example.com"))
                .thenReturn(false);

        when(passwordService.hashPassword("StrongPassword123!"))
                .thenReturn("hashed-password");

        when(accountRepository.insertPendingAccount(
                "vivek@example.com",
                "hashed-password",
                "Vivek"
        )).thenReturn(account);

        doThrow(new RuntimeException("Email delivery failed"))
                .when(emailVerificationService)
                .sendVerificationEmail(account);

        assertThrows(
                RuntimeException.class,
                () -> registrationService.register(request)
        );
    }
}
