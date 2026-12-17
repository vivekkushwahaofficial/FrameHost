package com.framehost.account.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.framehost.account.dto.AccountResponse;
import com.framehost.account.dto.EmailVerificationResponse;
import com.framehost.account.dto.LoginRequest;
import com.framehost.account.dto.RegisterRequest;
import com.framehost.account.dto.RegisterResponse;
import com.framehost.account.model.Account;
import com.framehost.account.model.AuthenticatedAccountSession;
import com.framehost.account.service.AccountCookieService;
import com.framehost.account.service.AccountSessionService;
import com.framehost.account.service.EmailVerificationService;
import com.framehost.account.service.LoginService;
import com.framehost.account.service.RegistrationService;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final RegistrationService registrationService;
    private final EmailVerificationService emailVerificationService;
    private final LoginService loginService;
    private final AccountCookieService accountCookieService;
    private final AccountSessionService accountSessionService;

    public AuthController(
            RegistrationService registrationService,
            EmailVerificationService emailVerificationService,
            LoginService loginService,
            AccountCookieService accountCookieService,
            AccountSessionService accountSessionService
    ) {
        this.registrationService = registrationService;
        this.emailVerificationService = emailVerificationService;
        this.loginService = loginService;
        this.accountCookieService = accountCookieService;
        this.accountSessionService = accountSessionService;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(
            @Valid @RequestBody RegisterRequest request
    ) {
        RegisterResponse response = registrationService.register(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping("/verify-email")
    public ResponseEntity<EmailVerificationResponse> verifyEmail(
            @RequestParam String token
    ) {
        emailVerificationService.verifyEmail(token);

        return ResponseEntity.ok(
                new EmailVerificationResponse(
                        "ACTIVE",
                        "Email verified successfully."
                )
        );
    }

    @PostMapping("/login")
    public ResponseEntity<AccountResponse> login(
            @Valid @RequestBody LoginRequest request
    ) {
        AuthenticatedAccountSession authenticated = loginService.login(
                request.email(),
                request.password()
        );

        ResponseCookie cookie = accountCookieService.createSessionCookie(
                authenticated.session().rawToken()
        );

        AccountResponse response = toAccountResponse(
                authenticated.account()
        );

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(response);
    }

    @GetMapping("/me")
    public ResponseEntity<AccountResponse> getCurrentAccount(
            HttpServletRequest request
    ) {
        String sessionToken = extractSessionToken(request);

        Account account = accountSessionService.validateSession(
                sessionToken
        );

        return ResponseEntity.ok(toAccountResponse(account));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            HttpServletRequest request
    ) {
        String sessionToken = extractSessionToken(request);

        accountSessionService.revokeSession(sessionToken);

        ResponseCookie clearedCookie
                = accountCookieService.clearSessionCookie();

        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, clearedCookie.toString())
                .build();
    }

    private String extractSessionToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();

        if (cookies == null) {
            return null;
        }

        String cookieName = accountCookieService.getCookieName();

        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }

        return null;
    }

    private AccountResponse toAccountResponse(Account account) {
        return new AccountResponse(
                account.id(),
                account.email(),
                account.displayName(),
                account.status().name()
        );
    }
}
