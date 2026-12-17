package com.framehost.account.dto;

import java.util.UUID;

public record AccountResponse(
    UUID accountId,
    String email,
    String displayName,
    String status
) {}
