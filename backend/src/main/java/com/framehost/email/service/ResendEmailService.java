package com.framehost.email.service;

import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.framehost.email.config.ResendProperties;
import com.framehost.email.exception.EmailDeliveryException;

// Implement email delivery using Resend.
@Service
public class ResendEmailService implements EmailService {

    private final RestClient restClient;
    private final ResendProperties properties;

    // Inject the HTTP client and email configuration.
    public ResendEmailService(
            RestClient resendRestClient,
            ResendProperties properties) {

        this.restClient = resendRestClient;
        this.properties = properties;
    }

    @Override
    public void sendVerificationEmail(
            String recipient,
            String displayName,
            String verificationUrl) {

        // Prevent email delivery when the provider is disabled.
        if (!properties.isEnabled()) {
            throw new EmailDeliveryException(
                    "Email delivery is currently disabled."
            );
        }

        // Validate the required configuration.
        if (properties.getApiKey() == null
                || properties.getApiKey().isBlank()
                || properties.getFrom() == null
                || properties.getFrom().isBlank()) {

            throw new EmailDeliveryException(
                    "Resend email configuration is incomplete."
            );
        }

        // Build a simple plain-text verification email.
        String message = """
                Hello %s,

                Welcome to FrameHost!

                Please verify your email address using the link below:

                %s

                If you did not create a FrameHost account, you can ignore this email.

                The FrameHost Team
                """.formatted(displayName, verificationUrl);

        try {
            // Send the email using Resend's API.
            restClient.post()
                    // Send request to Resend email endpoint.
                    .uri("/emails")
                    // Authenticate using the Resend API key.
                    .header(
                            "Authorization",
                            "Bearer " + properties.getApiKey()
                    )
                    // Send JSON request body.
                    .body(Map.of(
                            "from", properties.getFrom(),
                            "to", new String[]{recipient},
                            "subject", "Verify your FrameHost email",
                            "text", message
                    ))
                    // Execute the request.
                    .retrieve()
                    // We only need to know whether delivery was accepted.
                    .toBodilessEntity();

        } catch (RestClientException exception) {

            // Avoid exposing API keys or provider response details.
            throw new EmailDeliveryException(
                    "Unable to send the verification email.",
                    exception
            );
        }
    }
}
