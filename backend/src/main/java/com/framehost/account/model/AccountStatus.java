package com.framehost.account.model;

// Represents the lifecycle status of a registered account.
public enum AccountStatus {

    // Account created but email verification is pending.
    PENDING,
    // Email successfully verified and account activated.
    ACTIVE,
    // Account disabled by the application.
    DISABLED
}
