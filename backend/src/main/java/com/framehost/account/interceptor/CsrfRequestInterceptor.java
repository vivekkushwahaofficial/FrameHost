package com.framehost.account.interceptor;

import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.framehost.account.exception.CsrfValidationException;
import com.framehost.account.service.CsrfTokenService;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Validates CSRF tokens and request origins for account state-changing endpoints.
@Component
public class CsrfRequestInterceptor implements HandlerInterceptor {

    private static final String CSRF_COOKIE_NAME = "FRAMEHOST_CSRF";
    private static final String CSRF_HEADER_NAME = "X-CSRF-TOKEN";

    private final CsrfTokenService csrfTokenService;
    private final Set<String> allowedOrigins;

    public CsrfRequestInterceptor(
            CsrfTokenService csrfTokenService,
            @Value("${framehost.csrf.allowed-origins}") String allowedOrigins
    ) {
        this.csrfTokenService = csrfTokenService;

        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(origin -> origin.trim())
                .filter(origin -> !origin.isEmpty())
                .peek(origin -> validateOrigin(origin))
                .collect(Collectors.toUnmodifiableSet());

        if (this.allowedOrigins.isEmpty()) {
            throw new IllegalStateException(
                    "At least one CSRF allowed origin must be configured."
            );
        }
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) {
        // Validate only the intended account state-changing requests.
        if (!requiresCsrfProtection(request)) {
            return true;
        }

        // Reject missing or untrusted browser origins.
        String origin = request.getHeader("Origin");

        if (origin == null || !allowedOrigins.contains(origin)) {
            throw new CsrfValidationException();
        }

        // Read the CSRF token from the readable browser cookie.
        String cookieToken = extractCsrfCookie(request);

        // Read the matching token from the custom request header.
        String headerToken = request.getHeader(CSRF_HEADER_NAME);

        // Validate token equality, expiry and HMAC signature.
        if (!csrfTokenService.isValid(cookieToken, headerToken)) {
            throw new CsrfValidationException();
        }

        return true;
    }

    // Limits CSRF checks to account endpoints that change server state.
    private boolean requiresCsrfProtection(HttpServletRequest request) {

        // Only protect POST requests.
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return false;
        }

        // Prefer the servlet path when it is available.
        String requestPath = request.getServletPath();

        // Fall back to the request URI for MockMvc and other servlet mappings.
        if (requestPath == null || requestPath.isBlank()) {
            requestPath = request.getRequestURI();

            // Remove the context path if one exists.
            String contextPath = request.getContextPath();

            if (contextPath != null
                    && !contextPath.isEmpty()
                    && requestPath.startsWith(contextPath)) {

                requestPath = requestPath.substring(contextPath.length());
            }
        }

        // Protect only account-related state-changing endpoints.
        return "/api/auth/register".equals(requestPath)
                || "/api/auth/login".equals(requestPath)
                || "/api/auth/logout".equals(requestPath);
    }

    // Extracts the CSRF cookie without changing the HttpOnly session cookie.
    private String extractCsrfCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();

        if (cookies == null) {
            return null;
        }

        return Arrays.stream(cookies)
                .filter(cookie -> CSRF_COOKIE_NAME.equals(cookie.getName()))
                .map(cookie -> cookie.getValue())
                .findFirst()
                .orElse(null);
    }

    // Rejects malformed origins during application startup.
    private void validateOrigin(String origin) {
        try {
            URI uri = URI.create(origin);

            boolean validScheme = "http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme());

            boolean validOrigin = validScheme
                    && uri.getHost() != null
                    && uri.getRawUserInfo() == null
                    && (uri.getRawPath() == null || uri.getRawPath().isEmpty())
                    && uri.getRawQuery() == null
                    && uri.getRawFragment() == null;

            if (!validOrigin) {
                throw new IllegalStateException(
                        "Invalid CSRF allowed origin configuration."
                );
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Invalid CSRF allowed origin configuration.",
                    exception
            );
        }
    }
}
