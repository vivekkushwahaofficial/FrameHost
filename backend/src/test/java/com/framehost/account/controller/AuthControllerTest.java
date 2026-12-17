package com.framehost.account.controller;

import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.web.servlet.handler.MappedInterceptor;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

import com.framehost.account.config.CsrfConfig;
import com.framehost.account.dto.RegisterRequest;
import com.framehost.account.dto.RegisterResponse;
import com.framehost.account.exception.AccountAlreadyExistsException;
import com.framehost.account.exception.InvalidAccountSessionException;
import com.framehost.account.exception.InvalidVerificationTokenException;
import com.framehost.account.interceptor.CsrfRequestInterceptor;
import com.framehost.account.model.Account;
import com.framehost.account.model.AccountStatus;
import com.framehost.account.service.AccountCookieService;
import com.framehost.account.service.AccountSessionService;
import com.framehost.account.service.CsrfTokenService;
import com.framehost.account.service.EmailVerificationService;
import com.framehost.account.service.LoginService;
import com.framehost.account.service.RegistrationService;
import com.framehost.common.GlobalExceptionHandler;

import jakarta.servlet.http.Cookie;

@WebMvcTest(
        controllers = AuthController.class,
        properties = "framehost.csrf.allowed-origins=http://localhost:5173,https://frame-host.vercel.app"
)
@MockitoBean(types = LoginService.class)
@Import({
    GlobalExceptionHandler.class,
    CsrfConfig.class,
    CsrfRequestInterceptor.class
})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    // Mock registration service.
    @MockitoBean
    private RegistrationService registrationService;

    // Mock email verification service.
    @MockitoBean
    private EmailVerificationService emailVerificationService;

    // Mock CSRF token validation for controller tests.
    @MockitoBean
    private CsrfTokenService csrfTokenService;

    // Mock cookie service.
    @MockitoBean
    private AccountCookieService accountCookieService;

    @MockitoBean
    private AccountSessionService accountSessionService;

    @BeforeEach
    public void setUp() {
        when(csrfTokenService.isValid(
                "test-csrf-token",
                "test-csrf-token"
        )).thenReturn(true);
    }

    // Builds a POST request with valid test-only CSRF credentials.
    private MockHttpServletRequestBuilder postWithCsrf(String path) {
        return post(path)
                .header("Origin", "http://localhost:5173")
                .header("X-CSRF-TOKEN", "test-csrf-token")
                .cookie(new Cookie("FRAMEHOST_CSRF", "test-csrf-token"));
    }
    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void shouldRegisterAccountSuccessfully() throws Exception {

        RegisterResponse response = new RegisterResponse(
                UUID.randomUUID(),
                "vivek@example.com",
                "PENDING",
                "Registration successful. Please verify your email."
        );

        when(registrationService.register(any(RegisterRequest.class)))
                .thenReturn(response);

        String request = """
                {
                    "displayName": "Vivek",
                    "email": "vivek@example.com",
                    "password": "StrongPassword123!"
                }
                """;

        mockMvc.perform(postWithCsrf("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("vivek@example.com"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.accountId").exists());

        verify(registrationService).register(any(RegisterRequest.class));
    }

    @Test
    void shouldRejectInvalidRegistrationRequest() throws Exception {

        String request = """
                {
                    "displayName": "",
                    "email": "invalid-email",
                    "password": "short"
                }
                """;

        mockMvc.perform(postWithCsrf("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").exists());

        verifyNoInteractions(registrationService);
    }

    @Test
    void shouldRejectDuplicateEmail() throws Exception {

        when(registrationService.register(any(RegisterRequest.class)))
                .thenThrow(new AccountAlreadyExistsException());

        String request = """
                {
                    "displayName": "Vivek",
                    "email": "vivek@example.com",
                    "password": "StrongPassword123!"
                }
                """;

        mockMvc.perform(postWithCsrf("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(
                        "An account with this email address already exists."
                ));
    }

    @Test
    void shouldRejectMalformedJson() throws Exception {

        mockMvc.perform(postWithCsrf("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{invalid-json}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(registrationService);
    }

    @Test
    void shouldVerifyEmailSuccessfully() throws Exception {

        doNothing().when(emailVerificationService)
                .verifyEmail("valid-token");

        mockMvc.perform(get("/api/auth/verify-email")
                .param("token", "valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.message")
                        .value("Email verified successfully."));

        verify(emailVerificationService).verifyEmail("valid-token");
    }

    @Test
    void shouldRejectInvalidVerificationToken() throws Exception {

        doThrow(new InvalidVerificationTokenException())
                .when(emailVerificationService)
                .verifyEmail("invalid-token");

        mockMvc.perform(get("/api/auth/verify-email")
                .param("token", "invalid-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message")
                        .value("The verification link is invalid or has expired."));
    }

    @Test
    void shouldReturnCurrentAccountForValidSession() throws Exception {

        // Arrange: prepare an active account.
        Account account = new Account(
                UUID.randomUUID(),
                "vivek@example.com",
                "hashed-password",
                "Vivek",
                AccountStatus.ACTIVE,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );

        // Configure the expected cookie name.
        when(accountCookieService.getCookieName())
                .thenReturn("FRAMEHOST_SESSION");

        // Return the account when the session is valid.
        when(accountSessionService.validateSession("valid-session-token"))
                .thenReturn(account);

        // Act and assert.
        mockMvc.perform(get("/api/auth/me")
                .cookie(new Cookie(
                        "FRAMEHOST_SESSION",
                        "valid-session-token"
                )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("vivek@example.com"))
                .andExpect(jsonPath("$.displayName").value("Vivek"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.accountId").exists());

        // Verify session validation.
        verify(accountSessionService)
                .validateSession("valid-session-token");
    }

    @Test
    void shouldRejectCurrentAccountWhenSessionCookieIsMissing() throws Exception {

        // Arrange: configure the cookie name.
        when(accountCookieService.getCookieName())
                .thenReturn("FRAMEHOST_SESSION");

        // Missing session tokens must be rejected.
        when(accountSessionService.validateSession(null))
                .thenThrow(new InvalidAccountSessionException());

        // Act and assert.
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        verify(accountSessionService).validateSession(null);
    }

    @Test
    void shouldLogoutAndClearSessionCookie() throws Exception {

        // Arrange: configure the cookie name.
        when(accountCookieService.getCookieName())
                .thenReturn("FRAMEHOST_SESSION");

        // Prepare the cookie that should be cleared.
        ResponseCookie clearedCookie = ResponseCookie
                .from("FRAMEHOST_SESSION", "")
                .httpOnly(true)
                .secure(false)
                .path("/")
                .sameSite("Lax")
                .maxAge(0)
                .build();

        when(accountCookieService.clearSessionCookie())
                .thenReturn(clearedCookie);

        // Act and assert.
        mockMvc.perform(postWithCsrf("/api/auth/logout")
                .cookie(new Cookie(
                        "FRAMEHOST_SESSION",
                        "valid-session-token"
                )))
                .andExpect(status().isNoContent())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));

        // Verify that the session was revoked.
        verify(accountSessionService)
                .revokeSession("valid-session-token");

        // Verify that the browser cookie was cleared.
        verify(accountCookieService).clearSessionCookie();
    }

    @Test
    void shouldClearCookieEvenWhenLogoutSessionIsMissing() throws Exception {

        // Arrange: configure the cookie name.
        when(accountCookieService.getCookieName())
                .thenReturn("FRAMEHOST_SESSION");

        ResponseCookie clearedCookie = ResponseCookie
                .from("FRAMEHOST_SESSION", "")
                .httpOnly(true)
                .secure(false)
                .path("/")
                .sameSite("Lax")
                .maxAge(0)
                .build();

        when(accountCookieService.clearSessionCookie())
                .thenReturn(clearedCookie);

        // Act and assert.
        mockMvc.perform(postWithCsrf("/api/auth/logout"))
                .andExpect(status().isNoContent())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));

        // Revocation receives null; the service safely ignores it.
        verify(accountSessionService).revokeSession(null);

        verify(accountCookieService).clearSessionCookie();
    }

    @Test
    void shouldRejectRegistrationWithoutCsrfToken() throws Exception {

        String request = """
            {
                "displayName": "Vivek",
                "email": "vivek@example.com",
                "password": "StrongPassword123!"
            }
            """;

        mockMvc.perform(post("/api/auth/register")
                .header("Origin", "http://localhost:5173")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(registrationService);
    }

    @Test
    void shouldVerifyCsrfInterceptorRegistration() {

        var interceptors = handlerMapping.getAdaptedInterceptors();

        var csrfMappedInterceptor = Arrays.stream(interceptors)
                .filter(MappedInterceptor.class::isInstance)
                .map(MappedInterceptor.class::cast)
                .filter(mappedInterceptor
                        -> mappedInterceptor.getInterceptor() instanceof CsrfRequestInterceptor
                )
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "CsrfRequestInterceptor is not registered."
                ));

        MockHttpServletRequest request = new MockHttpServletRequest(
                "POST",
                "/api/auth/register"
        );
        ServletRequestPathUtils.parseAndCache(request);

        assertTrue(
                csrfMappedInterceptor.matches(request),
                "CSRF interceptor must match POST /api/auth/register."
        );
    }

}
