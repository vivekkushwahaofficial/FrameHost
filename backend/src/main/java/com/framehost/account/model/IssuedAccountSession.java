package com.framehost.account.model;

import java.time.Instant;

// Contains a newly issued session token.
// The raw token is returned only once to the caller.
public record IssuedAccountSession(
        String rawToken,
        Instant expiresAt
        ) {}
