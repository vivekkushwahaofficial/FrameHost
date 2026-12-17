package com.framehost.account.service;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

@Service
public class AccountCookieService {

    private final String cookieName;
    private final boolean secure;
    private final String sameSite;
    private final Duration maxAge;

    public AccountCookieService(
            @Value("${framehost.auth.cookie.name}") String cookieName,
            @Value("${framehost.auth.cookie.secure}") boolean secure,
            @Value("${framehost.auth.cookie.same-site}") String sameSite,
            @Value("${framehost.auth.cookie.max-age-seconds}") long maxAgeSeconds
    ) {
        this.cookieName = cookieName;
        this.secure = secure;
        this.sameSite = sameSite;
        this.maxAge = Duration.ofSeconds(maxAgeSeconds);

        if (cookieName == null || cookieName.isBlank()) {
            throw new IllegalArgumentException("Cookie name is required.");
        }

        if (!"Lax".equalsIgnoreCase(sameSite)
                && !"Strict".equalsIgnoreCase(sameSite)
                && !"None".equalsIgnoreCase(sameSite)) {
            throw new IllegalArgumentException("Unsupported SameSite value.");
        }

        if (maxAgeSeconds <= 0) {
            throw new IllegalArgumentException("Cookie max age must be positive.");
        }

        if ("None".equalsIgnoreCase(sameSite) && !secure) {
            throw new IllegalArgumentException(
                    "SameSite=None requires Secure cookies."
            );
        }
    }

    public ResponseCookie createSessionCookie(String rawSessionToken) {
        if (rawSessionToken == null || rawSessionToken.isBlank()) {
            throw new IllegalArgumentException("Session token is required.");
        }

        return ResponseCookie.from(cookieName, rawSessionToken)
                .httpOnly(true)
                .secure(secure)
                .path("/")
                .sameSite(sameSite)
                .maxAge(maxAge)
                .build();
    }

    public ResponseCookie clearSessionCookie() {
        return ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(secure)
                .path("/")
                .sameSite(sameSite)
                .maxAge(Duration.ZERO)
                .build();
    }

    public String getCookieName() {
        return cookieName;
    }
}
