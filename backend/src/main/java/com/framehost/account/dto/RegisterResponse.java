package com.framehost.account.dto;

import java.util.UUID;

// Represents the response returned after registration.
public record RegisterResponse(
        // Newly created account identifier.
        UUID accountId,
        // Registered email address.
        String email,
        // Account verification status.
        String status,
        // Inform the user about the next action.
        String message
        ) {

}
