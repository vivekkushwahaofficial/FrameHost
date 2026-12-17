package com.framehost.account.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.framehost.account.dto.EmailVerificationResponse;
import com.framehost.account.dto.RegisterRequest;
import com.framehost.account.dto.RegisterResponse;
import com.framehost.account.service.EmailVerificationService;
import com.framehost.account.service.RegistrationService;

import jakarta.validation.Valid;

// Handles account authentication-related HTTP endpoints.
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final RegistrationService registrationService;
    private final EmailVerificationService emailVerificationService;

    // Constructor injection.
    public AuthController(
            RegistrationService registrationService,
            EmailVerificationService emailVerificationService
    ) {
        this.registrationService = registrationService;
        this.emailVerificationService = emailVerificationService;
    }

    // POST /api/auth/register
    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(
            @Valid @RequestBody RegisterRequest request
    ) {
        RegisterResponse response = registrationService.register(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // GET /api/auth/verify-email?token=...
    @GetMapping("/verify-email")
    public ResponseEntity<EmailVerificationResponse> verifyEmail(
            @RequestParam String token
    ) {
        emailVerificationService.verifyEmail(token);

        EmailVerificationResponse response
                = new EmailVerificationResponse(
                        "ACTIVE",
                        "Email verified successfully."
                );

        return ResponseEntity.ok(response);
    }
}
