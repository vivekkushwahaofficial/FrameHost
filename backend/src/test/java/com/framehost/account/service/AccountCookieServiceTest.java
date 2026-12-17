package com.framehost.account.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

class AccountCookieServiceTest {

    private AccountCookieService cookieService;

    @BeforeEach
    void setUp() {
        cookieService = new AccountCookieService(
                "FRAMEHOST_SESSION",
                false,
                "Lax",
                604800
        );
    }

    @Test
    void shouldCreateSessionCookieWithExpectedAttributes() {
        ResponseCookie cookie
                = cookieService.createSessionCookie("test-session-token");

        assertEquals("FRAMEHOST_SESSION", cookie.getName());
        assertEquals("test-session-token", cookie.getValue());
        assertTrue(cookie.isHttpOnly());
        assertFalse(cookie.isSecure());
        assertEquals("/", cookie.getPath());
        assertEquals("Lax", cookie.getSameSite());
        assertEquals(604800, cookie.getMaxAge().getSeconds());
    }

    @Test
    void shouldClearSessionCookie() {
        ResponseCookie cookie = cookieService.clearSessionCookie();

        assertEquals("FRAMEHOST_SESSION", cookie.getName());
        assertEquals("", cookie.getValue());
        assertTrue(cookie.isHttpOnly());
        assertEquals("/", cookie.getPath());
        assertEquals("Lax", cookie.getSameSite());
        assertEquals(0, cookie.getMaxAge().getSeconds());
    }

    @Test
    void shouldCreateSecureCookieInProductionConfiguration() {
        AccountCookieService productionCookieService
                = new AccountCookieService(
                        "FRAMEHOST_SESSION",
                        true,
                        "Lax",
                        604800
                );

        ResponseCookie cookie
                = productionCookieService.createSessionCookie("test-token");

        assertTrue(cookie.isSecure());
        assertTrue(cookie.isHttpOnly());
    }

    @Test
    void shouldRejectSameSiteNoneWithoutSecure() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AccountCookieService(
                        "FRAMEHOST_SESSION",
                        false,
                        "None",
                        604800
                )
        );
    }
}
