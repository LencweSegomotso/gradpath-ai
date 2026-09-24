package ai.gradpath.backend.exception;

import ai.gradpath.backend.dto.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.Comparator;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps {@code AuthService}'s business exceptions and request-validation
 * failures to the shared {@link ApiError} JSON envelope. This advice only
 * ever sees exceptions thrown during a controller method's execution — it
 * has no role in the 401/403 cases Spring Security's filter chain already
 * owns via {@link ai.gradpath.backend.security.RestAuthenticationEntryPoint}
 * and {@link ai.gradpath.backend.security.RestAccessDeniedHandler}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String VALIDATION_MESSAGE_PREFIX = "Validation failed: ";

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        if (clock == null) {
            throw new IllegalStateException("clock must not be null");
        }
        this.clock = clock;
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<ApiError> handleDuplicateEmail(DuplicateEmailException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiError> handleInvalidCredentials(
        InvalidCredentialsException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidOrExpiredTokenException.class)
    public ResponseEntity<ApiError> handleInvalidOrExpiredToken(
        InvalidOrExpiredTokenException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String message = ex.getBindingResult().getFieldErrors().stream()
            .sorted(Comparator.comparing(FieldError::getField))
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining("; ", VALIDATION_MESSAGE_PREFIX, ""));
        return build(HttpStatus.BAD_REQUEST, message, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleMalformedRequestBody(
        HttpMessageNotReadableException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, "Request body is missing or malformed.", request);
    }

    @ExceptionHandler(AiServiceUnavailableException.class)
    public ResponseEntity<ApiError> handleAiServiceUnavailable(
        AiServiceUnavailableException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "AI service is temporarily unavailable.", request);
    }

    @ExceptionHandler(InvalidAiServiceResponseException.class)
    public ResponseEntity<ApiError> handleInvalidAiServiceResponse(
        InvalidAiServiceResponseException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_GATEWAY, "AI service returned an invalid response.", request);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiError> handleRateLimitExceeded(
        RateLimitExceededException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please try again later.", request);
    }

    @ExceptionHandler(InvalidResetTokenException.class)
    public ResponseEntity<ApiError> handleInvalidResetToken(InvalidResetTokenException ex, HttpServletRequest request) {
        // Fixed message, not ex.getMessage(): the handler must not depend
        // on every future throw site of this exception always passing the
        // same safe string (mirrors handleRateLimitExceeded above).
        return build(HttpStatus.BAD_REQUEST, "password reset token is invalid or expired", request);
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, HttpServletRequest request) {
        ApiError body = new ApiError(
            clock.instant(),
            status.value(),
            status.getReasonPhrase(),
            message,
            request.getRequestURI()
        );
        return ResponseEntity.status(status).body(body);
    }
}
