package com.framehost.common;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.framehost.account.exception.AccountAlreadyExistsException;
import com.framehost.account.exception.CsrfValidationException;
import com.framehost.account.exception.InvalidAccountSessionException;
import com.framehost.account.exception.InvalidCredentialsException;
import com.framehost.account.exception.InvalidVerificationTokenException;
import com.framehost.device.service.DeviceNotFoundException;
import com.framehost.email.exception.EmailDeliveryException;
import com.framehost.room.service.RoomFullException;
import com.framehost.room.service.RoomNotFoundException;
import com.framehost.room.service.RoomOperationConflictException;

// Centralizes API exception handling.
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log
            = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Handles missing or invalid authentication credentials.
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthentication(
            AuthenticationException exception
    ) {
        return createErrorResponse(
                HttpStatus.UNAUTHORIZED,
                exception.getMessage()
        );
    }

    // Handles authenticated devices without sufficient permissions.
    @ExceptionHandler(AuthorizationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthorization(
            AuthorizationException exception
    ) {
        return createErrorResponse(
                HttpStatus.FORBIDDEN,
                exception.getMessage()
        );
    }

    // Handles requests for rooms that do not exist.
    @ExceptionHandler(RoomNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleRoomNotFound(
            RoomNotFoundException exception
    ) {
        return createErrorResponse(
                HttpStatus.NOT_FOUND,
                exception.getMessage()
        );
    }

    // Handles requests for devices that do not exist.
    @ExceptionHandler(DeviceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleDeviceNotFound(
            DeviceNotFoundException exception
    ) {
        return createErrorResponse(
                HttpStatus.NOT_FOUND,
                exception.getMessage()
        );
    }

    // Handles attempts to join full rooms.
    @ExceptionHandler(RoomFullException.class)
    public ResponseEntity<ApiErrorResponse> handleRoomFull(
            RoomFullException exception
    ) {
        return createErrorResponse(
                HttpStatus.CONFLICT,
                exception.getMessage()
        );
    }

    // Handles operations that violate room business rules.
    @ExceptionHandler(RoomOperationConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleRoomOperationConflict(
            RoomOperationConflictException exception
    ) {
        return createErrorResponse(
                HttpStatus.CONFLICT,
                exception.getMessage()
        );
    }

    // Handles invalid request bodies.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException exception
    ) {
        String message = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(error -> error.getDefaultMessage())
                .orElse("Invalid request");

        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    // Handles room-code generation failures.
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalState(
            IllegalStateException exception
    ) {
        return createErrorResponse(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.getMessage()
        );
    }

    // Handles unexpected application errors.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(
            Exception exception
    ) {
        log.error("Unexpected API exception", exception);

        return createErrorResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred."
        );
    }

    // Handles malformed JSON request bodies.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidRequestBody(
            HttpMessageNotReadableException exception
    ) {
        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                "Invalid request body."
        );
    }

    // Handles attempts to register an existing email address.
    @ExceptionHandler(AccountAlreadyExistsException.class)
    public ResponseEntity<ApiErrorResponse> handleAccountAlreadyExists(
            AccountAlreadyExistsException exception
    ) {
        return createErrorResponse(
                HttpStatus.CONFLICT,
                exception.getMessage()
        );
    }

    // Handles invalid or expired email verification tokens.
    @ExceptionHandler(InvalidVerificationTokenException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidVerificationToken(
            InvalidVerificationTokenException exception
    ) {
        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                exception.getMessage()
        );
    }

    // Handles invalid account login credentials.
    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidCredentials(
            InvalidCredentialsException exception
    ) {
        return createErrorResponse(
                HttpStatus.UNAUTHORIZED,
                exception.getMessage()
        );
    }

    // Handles missing, invalid, expired or revoked account sessions.
    @ExceptionHandler(InvalidAccountSessionException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidAccountSession(
            InvalidAccountSessionException exception
    ) {
        return createErrorResponse(
                HttpStatus.UNAUTHORIZED,
                exception.getMessage()
        );
    }

    // Handles failed CSRF token and request-origin validation.
    @ExceptionHandler(CsrfValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleCsrfValidation(
            CsrfValidationException exception
    ) {
        return createErrorResponse(
                HttpStatus.FORBIDDEN,
                exception.getMessage()
        );
    }
    // Dedicated EmailDeliveryException handler
    @ExceptionHandler(EmailDeliveryException.class)
    public ResponseEntity<ApiErrorResponse> handleEmailDelivery(
            EmailDeliveryException exception
    ) {
        log.error("Verification email delivery failed", exception);

        return createErrorResponse(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Unable to send the verification email. Please try again later."
        );
    }

    // Creates a consistent API error response.
    private ResponseEntity<ApiErrorResponse> createErrorResponse(
            HttpStatus status,
            String message
    ) {
        ApiErrorResponse response = new ApiErrorResponse(
                status.value(),
                message,
                Instant.now()
        );

        return ResponseEntity
                .status(status)
                .body(response);
    }

    // Standard API error structure.
    public record ApiErrorResponse(
            int status,
            String message,
            Instant timestamp
            ) {

    }
}
