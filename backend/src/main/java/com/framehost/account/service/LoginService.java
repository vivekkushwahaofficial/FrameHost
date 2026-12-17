package com.framehost.account.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.framehost.account.exception.InvalidCredentialsException;
import com.framehost.account.model.Account;
import com.framehost.account.model.AccountStatus;
import com.framehost.account.model.AuthenticatedAccountSession;
import com.framehost.account.model.IssuedAccountSession;
import com.framehost.account.repository.AccountRepository;

@Service
public class LoginService {

    private final AccountRepository accountRepository;
    private final PasswordService passwordService;
    private final AccountSessionService accountSessionService;

    public LoginService(
            AccountRepository accountRepository,
            PasswordService passwordService,
            AccountSessionService accountSessionService
    ) {
        this.accountRepository = accountRepository;
        this.passwordService = passwordService;
        this.accountSessionService = accountSessionService;
    }

    @Transactional
    public AuthenticatedAccountSession login(
            String email,
            String password
    ) {
        Account account = accountRepository.findByEmail(email)
                .orElseThrow(InvalidCredentialsException::new);

        if (account.status() != AccountStatus.ACTIVE
                || account.passwordHash() == null) {
            throw new InvalidCredentialsException();
        }

        boolean passwordMatches = passwordService.matches(
                password,
                account.passwordHash()
        );

        if (!passwordMatches) {
            throw new InvalidCredentialsException();
        }

        IssuedAccountSession session
                = accountSessionService.createSession(account.id());

        return new AuthenticatedAccountSession(account, session);
    }
}
