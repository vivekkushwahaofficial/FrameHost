package com.framehost.account.model;

import java.time.Instant;
import java.util.UUID;

// Represents an authenticated account session.
public record AccountSession(
        UUID id,
        UUID accountId,
        String tokenHash,
        Instant expiresAt,
        Instant revokedAt,
        Instant lastUsedAt,
        Instant createdAt
        ) {}
