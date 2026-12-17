package com.framehost.account.controller;

import java.util.UUID;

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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.framehost.account.dto.RegisterRequest;
import com.framehost.account.dto.RegisterResponse;
import com.framehost.account.exception.AccountAlreadyExistsException;
import com.framehost.account.exception.InvalidVerificationTokenException;
import com.framehost.account.service.EmailVerificationService;
import com.framehost.account.service.RegistrationService;
import com.framehost.common.GlobalExceptionHandler;

@WebMvcTest(AuthController.class)
@Import(GlobalExceptionHandler.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RegistrationService registrationService;

    @MockitoBean
    private EmailVerificationService emailVerificationService;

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

        mockMvc.perform(post("/api/auth/register")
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

        mockMvc.perform(post("/api/auth/register")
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

        mockMvc.perform(post("/api/auth/register")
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

        mockMvc.perform(post("/api/auth/register")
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
}
