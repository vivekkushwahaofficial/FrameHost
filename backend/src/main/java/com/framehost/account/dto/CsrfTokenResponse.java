package com.framehost.account.dto;

// Response returned when the frontend requests a CSRF token.
public record CsrfTokenResponse(
        String token
        ) {

}
