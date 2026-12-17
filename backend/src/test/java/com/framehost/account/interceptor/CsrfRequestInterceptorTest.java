package com.framehost.account.interceptor;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.framehost.account.exception.CsrfValidationException;
import com.framehost.account.service.CsrfTokenService;

import jakarta.servlet.http.Cookie;

class CsrfRequestInterceptorTest {

    private CsrfTokenService csrfTokenService;
    private CsrfRequestInterceptor interceptor;

    @BeforeEach
    public void setUp() {
        csrfTokenService = mock(CsrfTokenService.class);

        interceptor = new CsrfRequestInterceptor(
                csrfTokenService,
                "http://localhost:5173,https://frame-host.vercel.app"
        );
    }

    @Test
    void shouldAllowRequestWithValidCsrfTokenAndOrigin() {
        MockHttpServletRequest request = createProtectedRequest();

        when(csrfTokenService.isValid(
                "valid-token",
                "valid-token"
        )).thenReturn(true);

        assertDoesNotThrow(()
                -> interceptor.preHandle(
                        request,
                        new MockHttpServletResponse(),
                        new Object()
                )
        );

        verify(csrfTokenService).isValid(
                "valid-token",
                "valid-token"
        );
    }

    @Test
    void shouldRejectRequestWithoutOrigin() {
        MockHttpServletRequest request = createProtectedRequest();
        request.removeHeader("Origin");

        CsrfValidationException exception = assertThrows(
                CsrfValidationException.class,
                () -> interceptor.preHandle(
                        request,
                        new MockHttpServletResponse(),
                        new Object()
                )
        );

        assertEquals("CSRF validation failed.", exception.getMessage());

        verifyNoInteractions(csrfTokenService);
    }

    @Test
    void shouldRejectUntrustedOrigin() {
        MockHttpServletRequest request = createProtectedRequest();
        request.removeHeader("Origin");
        request.addHeader("Origin", "https://attacker.example");

        CsrfValidationException exception = assertThrows(
                CsrfValidationException.class,
                () -> interceptor.preHandle(
                        request,
                        new MockHttpServletResponse(),
                        new Object()
                )
        );

        assertEquals("CSRF validation failed.", exception.getMessage());

        verifyNoInteractions(csrfTokenService);
    }

    @Test
    void shouldRejectRequestWithoutCsrfCookie() {
        MockHttpServletRequest request = createProtectedRequest();
        request.setCookies();

        CsrfValidationException exception = assertThrows(
                CsrfValidationException.class,
                () -> interceptor.preHandle(
                        request,
                        new MockHttpServletResponse(),
                        new Object()
                )
        );

        assertEquals("CSRF validation failed.", exception.getMessage());

        verify(csrfTokenService).isValid(null, "valid-token");
    }

    @Test
    void shouldRejectRequestWithoutCsrfHeader() {
        MockHttpServletRequest request = createProtectedRequest();
        request.removeHeader("X-CSRF-TOKEN");

        CsrfValidationException exception = assertThrows(
                CsrfValidationException.class,
                () -> interceptor.preHandle(
                        request,
                        new MockHttpServletResponse(),
                        new Object()
                )
        );

        assertEquals("CSRF validation failed.", exception.getMessage());

        verify(csrfTokenService).isValid("valid-token", null);
    }

    @Test
    void shouldRejectInvalidCsrfToken() {
        MockHttpServletRequest request = createProtectedRequest();

        // Replace the original valid header with a tampered token.
        request.removeHeader("X-CSRF-TOKEN");
        request.addHeader("X-CSRF-TOKEN", "tampered-token");

        when(csrfTokenService.isValid(
                "valid-token",
                "tampered-token"
        )).thenReturn(false);

        CsrfValidationException exception = assertThrows(
                CsrfValidationException.class,
                () -> interceptor.preHandle(
                        request,
                        new MockHttpServletResponse(),
                        new Object()
                )
        );

        assertEquals("CSRF validation failed.", exception.getMessage());

        verify(csrfTokenService).isValid(
                "valid-token",
                "tampered-token"
        );
    }

    @Test
    void shouldNotRequireCsrfForGetRequests() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setServletPath("/api/auth/me");

        boolean result = interceptor.preHandle(
                request,
                new MockHttpServletResponse(),
                new Object()
        );

        assertTrue(result);
        verifyNoInteractions(csrfTokenService);
    }

    @Test
    void shouldNotRequireCsrfForGuestRoomRequests() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setServletPath("/api/rooms");

        assertDoesNotThrow(()
                -> interceptor.preHandle(
                        request,
                        new MockHttpServletResponse(),
                        new Object()
                )
        );

        verifyNoInteractions(csrfTokenService);
    }

    private MockHttpServletRequest createProtectedRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        request.setMethod("POST");
        request.setServletPath("/api/auth/register");

        request.addHeader("Origin", "http://localhost:5173");
        request.addHeader("X-CSRF-TOKEN", "valid-token");

        request.setCookies(
                new Cookie("FRAMEHOST_CSRF", "valid-token")
        );

        return request;
    }
}
