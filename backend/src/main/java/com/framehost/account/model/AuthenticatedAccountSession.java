package com.framehost.account.model;

// Contains the authenticated account and its newly issued session.
public record AuthenticatedAccountSession(
    Account account,
    IssuedAccountSession session
) {}
