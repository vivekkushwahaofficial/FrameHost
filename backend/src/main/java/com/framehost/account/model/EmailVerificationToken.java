package com.framehost.account.model;

import java.time.Instant;
import java.util.UUID;

public record EmailVerificationToken(
        UUID id,
        UUID accountId,
        String tokenHash,
        Instant expiresAt,
        Instant consumedAt,
        Instant createdAt
        ) {}
