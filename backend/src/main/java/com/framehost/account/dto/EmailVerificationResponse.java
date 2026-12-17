package com.framehost.account.dto;

// Response returned after successful email verification.
public record EmailVerificationResponse(
        String status,
        String message
        ) {}
