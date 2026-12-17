package com.framehost.account.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.framehost.account.dto.RegisterRequest;
import com.framehost.account.dto.RegisterResponse;
import com.framehost.account.exception.AccountAlreadyExistsException;
import com.framehost.account.model.Account;
import com.framehost.account.repository.AccountRepository;

@Service
public class RegistrationService {

    private final AccountRepository accountRepository;
    private final PasswordService passwordService;
    private final EmailVerificationService emailVerificationService;

    // Constructor injection keeps dependencies explicit and testable.
    public RegistrationService(
            AccountRepository accountRepository,
            PasswordService passwordService,
            EmailVerificationService emailVerificationService
    ) {
        this.accountRepository = accountRepository;
        this.passwordService = passwordService;
        this.emailVerificationService = emailVerificationService;
    }

    // Create a pending account and send its verification email.
    @Transactional
    public RegisterResponse register(RegisterRequest request) {

        // Normalize the email before checking for an existing account.
        String email = request.email().trim().toLowerCase(
                java.util.Locale.ROOT
        );

        // Reject an email address that is already registered.
        if (accountRepository.existsByEmail(email)) {
            throw new AccountAlreadyExistsException();
        }

        // Hash the password before storing it.
        String passwordHash = passwordService.hashPassword(
                request.password()
        );

        // Insert the account with PENDING verification status.
        Account account = accountRepository.insertPendingAccount(
                email,
                passwordHash,
                request.displayName()
        );

        // Generate a secure token, save its hash and send the email.
        // If email delivery fails, the database transaction rolls back.
        emailVerificationService.sendVerificationEmail(account);

        // Return safe account information without exposing the password.
        return new RegisterResponse(
                account.id(),
                account.email(),
                account.status().name(),
                "Registration successful. Please verify your email."
        );
    }
}
