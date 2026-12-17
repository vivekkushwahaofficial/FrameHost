package com.framehost.account.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Represents the registration request from the frontend.
public record RegisterRequest(
        // User's display name.
        @NotBlank(message = "Display name is required.")
        @Size(max = 100, message = "Display name must not exceed 100 characters.")
        String displayName,
        // User's email address.
        @NotBlank(message = "Email is required.")
        @Email(message = "Please provide a valid email address.")
        @Size(max = 255, message = "Email must not exceed 255 characters.")
        String email,
        // User's password.
        @NotBlank(message = "Password is required.")
        @Size(min = 12, max = 72,
                message = "Password must contain between 12 and 72 characters.")
        String password
        ) {

}
