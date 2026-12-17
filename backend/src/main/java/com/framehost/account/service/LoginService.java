package com.framehost.account.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.framehost.account.exception.InvalidCredentialsException;
import com.framehost.account.model.Account;
import com.framehost.account.model.AccountStatus;
import com.framehost.account.model.IssuedAccountSession;
import com.framehost.account.repository.AccountRepository;

// Handles account login and credential verification.
@Service
public class LoginService {

    private final AccountRepository accountRepository;
    private final PasswordService passwordService;
    private final AccountSessionService accountSessionService;

    // Constructor injection.
    public LoginService(
            AccountRepository accountRepository,
            PasswordService passwordService,
            AccountSessionService accountSessionService
    ) {
        this.accountRepository = accountRepository;
        this.passwordService = passwordService;
        this.accountSessionService = accountSessionService;
    }

    // Authenticates an active account and creates a session.
    @Transactional
    public IssuedAccountSession login(String email, String password) {

        // Find the account using its normalized email address.
        Account account = accountRepository.findByEmail(email)
                .orElseThrow(InvalidCredentialsException::new);

        // Reject pending, disabled, and Google-only accounts.
        if (account.status() != AccountStatus.ACTIVE
                || account.passwordHash() == null) {
            throw new InvalidCredentialsException();
        }

        // Verify the supplied password against the BCrypt hash.
        boolean passwordMatches = passwordService.matches(
                password,
                account.passwordHash()
        );

        // Never reveal whether the email or password was incorrect.
        if (!passwordMatches) {
            throw new InvalidCredentialsException();
        }

        // Create a secure account session.
        return accountSessionService.createSession(account.id());
    }
}
