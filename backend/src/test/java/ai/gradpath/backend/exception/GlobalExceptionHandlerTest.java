package ai.gradpath.backend.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ai.gradpath.backend.dto.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

/**
 * Unit tests for {@link GlobalExceptionHandler}'s own mapping logic, in
 * isolation from Spring MVC dispatch. {@code AuthControllerTest} already
 * proves this advice is wired into the real dispatch chain for realistic
 * request shapes; this class exists specifically to deterministically prove
 * the field-error sorting behaviour, which is impractical to force via a
 * real HTTP call since Bean Validation's actual field-iteration order isn't
 * something a test can reliably control.
 */
class GlobalExceptionHandlerTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-01-01T00:00:00Z");

    private final Clock clock = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(clock);
    private final HttpServletRequest request = mock(HttpServletRequest.class);

    @Test
    void handleDuplicateEmail_returns409WithApiError() {
        when(request.getRequestURI()).thenReturn("/api/v1/auth/register");

        ResponseEntity<ApiError> response =
            handler.handleDuplicateEmail(new DuplicateEmailException("email is already registered"), request);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        ApiError body = response.getBody();
        assertEquals(FIXED_INSTANT, body.timestamp());
        assertEquals(409, body.status());
        assertEquals("Conflict", body.error());
        assertEquals("email is already registered", body.message());
        assertEquals("/api/v1/auth/register", body.path());
    }

    @Test
    void handleInvalidCredentials_returns401WithApiError() {
        when(request.getRequestURI()).thenReturn("/api/v1/auth/login");

        ResponseEntity<ApiError> response =
            handler.handleInvalidCredentials(new InvalidCredentialsException("invalid email or password"), request);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals("invalid email or password", response.getBody().message());
        assertEquals("/api/v1/auth/login", response.getBody().path());
    }

    @Test
    void handleInvalidOrExpiredToken_returns401WithApiError() {
        when(request.getRequestURI()).thenReturn("/api/v1/auth/refresh");

        ResponseEntity<ApiError> response = handler.handleInvalidOrExpiredToken(
            new InvalidOrExpiredTokenException("refresh token is invalid or expired"), request
        );

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals("refresh token is invalid or expired", response.getBody().message());
        assertEquals("/api/v1/auth/refresh", response.getBody().path());
    }

    @Test
    void handleValidation_sortsFieldErrorsDeterministically() {
        when(request.getRequestURI()).thenReturn("/api/v1/auth/register");
        BindingResult bindingResult = mock(BindingResult.class);
        when(bindingResult.getFieldErrors()).thenReturn(List.of(
            new FieldError("registerRequest", "password", "size must be between 8 and 64"),
            new FieldError("registerRequest", "email", "must not be blank")
        ));
        MethodArgumentNotValidException ex = mock(MethodArgumentNotValidException.class);
        when(ex.getBindingResult()).thenReturn(bindingResult);

        ResponseEntity<ApiError> response = handler.handleValidation(ex, request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(
            "Validation failed: email: must not be blank; password: size must be between 8 and 64",
            response.getBody().message()
        );
    }

    @Test
    void handleMalformedRequestBody_returnsFixedSafeMessage() {
        when(request.getRequestURI()).thenReturn("/api/v1/auth/login");
        HttpMessageNotReadableException ex = mock(HttpMessageNotReadableException.class);

        ResponseEntity<ApiError> response = handler.handleMalformedRequestBody(ex, request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("Request body is missing or malformed.", response.getBody().message());
    }

    @Test
    void handleInvalidResetToken_returns400WithFixedSafeMessage_ignoringExceptionMessage() {
        when(request.getRequestURI()).thenReturn("/api/v1/auth/password-reset/confirm");

        // Deliberately passes a DIFFERENT message into the exception to
        // prove the handler returns its own fixed string rather than
        // ex.getMessage() — a future throw site with an unsafe message
        // must not be able to leak it through this response.
        ResponseEntity<ApiError> response = handler.handleInvalidResetToken(
            new InvalidResetTokenException("some other internal detail"), request
        );

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().status());
        assertEquals("password reset token is invalid or expired", response.getBody().message());
        assertEquals("/api/v1/auth/password-reset/confirm", response.getBody().path());
    }

    @Test
    void handleRateLimitExceeded_returns429WithSafeFixedMessage() {
        when(request.getRequestURI()).thenReturn("/api/v1/auth/login");

        ResponseEntity<ApiError> response = handler.handleRateLimitExceeded(
            new RateLimitExceededException("too many login attempts, please try again later"), request
        );

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, response.getStatusCode());
        assertEquals(429, response.getBody().status());
        assertEquals("Too many requests. Please try again later.", response.getBody().message());
        assertEquals("/api/v1/auth/login", response.getBody().path());
    }
}
