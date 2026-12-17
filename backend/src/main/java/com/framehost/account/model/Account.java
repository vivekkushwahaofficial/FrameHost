package com.framehost.account.model;

import java.time.Instant;
import java.util.UUID;

// Represents a registered FrameHost account.
public record Account(
        // Unique account identifier.
        UUID id,
        // Normalized email address.
        String email,
        // BCrypt password hash; null for Google-only accounts.
        String passwordHash,
        // User's display name.
        String displayName,
        // Current account lifecycle status.
        AccountStatus status,
        // Timestamp when email verification succeeded.
        Instant emailVerifiedAt,
        // Account creation timestamp.
        Instant createdAt,
        // Last account update timestamp.
        Instant updatedAt
        ) {

}
