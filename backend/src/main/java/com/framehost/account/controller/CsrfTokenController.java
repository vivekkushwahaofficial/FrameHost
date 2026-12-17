package com.framehost.account.controller;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.framehost.account.dto.CsrfTokenResponse;
import com.framehost.account.service.CsrfTokenService;

@RestController
@RequestMapping("/api/auth")
public class CsrfTokenController {

    private static final String CSRF_COOKIE_NAME = "FRAMEHOST_CSRF";

    private static final Duration CSRF_COOKIE_MAX_AGE
            = Duration.ofMinutes(30);

    private final CsrfTokenService csrfTokenService;
    private final boolean secureCookie;

    public CsrfTokenController(
            CsrfTokenService csrfTokenService,
            @Value("${framehost.auth.cookie.secure}") boolean secureCookie
    ) {
        this.csrfTokenService = csrfTokenService;
        this.secureCookie = secureCookie;
    }

    // Issue a CSRF token to the frontend.
    @GetMapping("/csrf")
    public ResponseEntity<CsrfTokenResponse> getCsrfToken() {

        // Generate a cryptographically signed token.
        String token = csrfTokenService.generateToken();

        // Create a readable CSRF cookie.
        ResponseCookie csrfCookie = ResponseCookie
                .from(CSRF_COOKIE_NAME, token)
                .httpOnly(false)
                .secure(secureCookie)
                .path("/")
                .sameSite("Lax")
                .maxAge(CSRF_COOKIE_MAX_AGE)
                .build();

        // Return the same token in the response body.
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, csrfCookie.toString())
                .cacheControl(CacheControl.noStore())
                .body(new CsrfTokenResponse(token));
    }
}
