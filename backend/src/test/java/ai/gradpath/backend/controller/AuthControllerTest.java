package ai.gradpath.backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.gradpath.backend.config.CorsConfig;
import ai.gradpath.backend.dto.LoginRequest;
import ai.gradpath.backend.dto.PasswordResetConfirmRequest;
import ai.gradpath.backend.dto.PasswordResetRequest;
import ai.gradpath.backend.dto.RefreshRequest;
import ai.gradpath.backend.dto.RegisterRequest;
import ai.gradpath.backend.entity.AccountStatus;
import ai.gradpath.backend.entity.UserRole;
import ai.gradpath.backend.exception.DuplicateEmailException;
import ai.gradpath.backend.exception.GlobalExceptionHandler;
import ai.gradpath.backend.exception.InvalidCredentialsException;
import ai.gradpath.backend.exception.InvalidOrExpiredTokenException;
import ai.gradpath.backend.exception.InvalidResetTokenException;
import ai.gradpath.backend.exception.RateLimitExceededException;
import ai.gradpath.backend.security.JwtService;
import ai.gradpath.backend.security.RestAccessDeniedHandler;
import ai.gradpath.backend.security.RestAuthenticationEntryPoint;
import ai.gradpath.backend.security.SecurityConfig;
import ai.gradpath.backend.service.AuthService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/**
 * Slice test for {@link AuthController} against the real M1 security chain
 * (mirroring {@code SecurityConfigTest}'s approach) with only
 * {@link AuthService} mocked. Register/login/refresh's public-route status
 * at the {@code SecurityConfig} filter level is already dedicated-tested by
 * {@code SecurityConfigTest}; this class does not repeat that assertion — it
 * simply never attaches an Authorization header for those three endpoints,
 * which incidentally confirms the same thing as a side effect of testing the
 * actual business behaviour.
 */
@WebMvcTest(controllers = AuthController.class)
@Import({
    SecurityConfig.class,
    CorsConfig.class,
    JwtService.class,
    RestAuthenticationEntryPoint.class,
    RestAccessDeniedHandler.class,
    GlobalExceptionHandler.class,
    AuthControllerTest.FixedClockConfig.class
})
class AuthControllerTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;

    @Test
    void register_returns201AndCallsAuthServiceWithRequestIp() throws Exception {
        UUID userId = UUID.randomUUID();
        when(authService.register("student@example.com", "password123", "127.0.0.1"))
            .thenReturn(new AuthService.RegisteredUser(
                userId, "student@example.com", UserRole.STUDENT, AccountStatus.ACTIVE
            ));

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest("student@example.com", "password123"))))
            .andExpect(status().isCreated())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.userId").value(userId.toString()))
            .andExpect(jsonPath("$.email").value("student@example.com"))
            .andExpect(jsonPath("$.role").value("STUDENT"))
            .andExpect(jsonPath("$.status").value("ACTIVE"));

        verify(authService).register("student@example.com", "password123", "127.0.0.1");
    }

    @Test
    void login_returns200AndCallsAuthServiceWithRequestIp() throws Exception {
        UUID userId = UUID.randomUUID();
        when(authService.login("student@example.com", "password123", "127.0.0.1"))
            .thenReturn(new AuthService.AuthResult(
                "access-token", 900L, "raw-refresh-token",
                userId, "student@example.com", UserRole.STUDENT, AccountStatus.ACTIVE
            ));

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("student@example.com", "password123"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value("access-token"))
            .andExpect(jsonPath("$.expiresInSeconds").value(900))
            .andExpect(jsonPath("$.refreshToken").value("raw-refresh-token"))
            .andExpect(jsonPath("$.userId").value(userId.toString()))
            .andExpect(jsonPath("$.email").value("student@example.com"))
            .andExpect(jsonPath("$.role").value("STUDENT"))
            .andExpect(jsonPath("$.status").value("ACTIVE"));

        verify(authService).login("student@example.com", "password123", "127.0.0.1");
    }

    @Test
    void login_whenRateLimitExceeded_returns429WithSafeBodyAndNoInternalDetails() throws Exception {
        when(authService.login("student@example.com", "password123", "127.0.0.1"))
            .thenThrow(new RateLimitExceededException("too many login attempts, please try again later"));

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("student@example.com", "password123"))))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.status").value(429))
            .andExpect(jsonPath("$.message").value("Too many requests. Please try again later."))
            .andExpect(jsonPath("$.path").value("/api/v1/auth/login"));
    }

    @Test
    void register_whenRateLimitExceeded_returns429WithSafeBodyAndNoInternalDetails() throws Exception {
        when(authService.register("student@example.com", "password123", "127.0.0.1"))
            .thenThrow(new RateLimitExceededException("too many registration attempts, please try again later"));

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest("student@example.com", "password123"))))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.status").value(429))
            .andExpect(jsonPath("$.message").value("Too many requests. Please try again later."))
            .andExpect(jsonPath("$.path").value("/api/v1/auth/register"));
    }

    @Test
    void refresh_returns200AndCallsAuthServiceWithRequestIp() throws Exception {
        UUID userId = UUID.randomUUID();
        when(authService.refresh("raw-old-token", "127.0.0.1"))
            .thenReturn(new AuthService.AuthResult(
                "new-access-token", 900L, "raw-new-token",
                userId, "student@example.com", UserRole.STUDENT, AccountStatus.ACTIVE
            ));

        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshRequest("raw-old-token"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value("new-access-token"))
            .andExpect(jsonPath("$.refreshToken").value("raw-new-token"));

        verify(authService).refresh("raw-old-token", "127.0.0.1");
    }

    @Test
    void logout_returns204AndCallsAuthServiceWithPrincipalUserId() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = jwtService.issueAccessToken(userId, "student@example.com", UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        verify(authService).logout(userId);
    }

    @Test
    void logout_withoutToken_returns401AndDoesNotCallAuthService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(authService);
    }

    @Test
    void me_returns200WithCurrentUserForAuthenticatedPrincipal() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = jwtService.issueAccessToken(userId, "student@example.com", UserRole.STUDENT);
        when(authService.me(userId))
            .thenReturn(new AuthService.CurrentUser(userId, "student@example.com", UserRole.STUDENT, AccountStatus.ACTIVE));

        mockMvc.perform(get("/api/v1/auth/me")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(userId.toString()))
            .andExpect(jsonPath("$.email").value("student@example.com"))
            .andExpect(jsonPath("$.role").value("STUDENT"))
            .andExpect(jsonPath("$.status").value("ACTIVE"));

        verify(authService).me(userId);
    }

    @Test
    void me_withoutToken_returns401AndDoesNotCallAuthService() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(authService);
    }

    @Test
    void register_withBlankEmail_returns400AndDoesNotCallAuthService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest("", "password123"))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.path").value("/api/v1/auth/register"));

        verifyNoInteractions(authService);
    }

    @Test
    void register_withShortPassword_returns400AndDoesNotCallAuthService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest("student@example.com", "short"))))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void login_withBlankPassword_returns400AndDoesNotCallAuthService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("student@example.com", ""))))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void refresh_withBlankToken_returns400AndDoesNotCallAuthService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshRequest(""))))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void register_withMalformedJson_returns400WithApiError() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{not-valid-json"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.message").value("Request body is missing or malformed."))
            .andExpect(jsonPath("$.timestamp").value(FIXED_INSTANT.toString()));

        verifyNoInteractions(authService);
    }

    @Test
    void register_whenEmailAlreadyExists_returns409ApiError() throws Exception {
        when(authService.register(any(), any(), any()))
            .thenThrow(new DuplicateEmailException("email is already registered"));

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest("student@example.com", "password123"))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.error").value("Conflict"))
            .andExpect(jsonPath("$.message").value("email is already registered"))
            .andExpect(jsonPath("$.path").value("/api/v1/auth/register"))
            .andExpect(jsonPath("$.timestamp").value(FIXED_INSTANT.toString()));
    }

    @Test
    void login_withInvalidCredentials_returns401ApiError() throws Exception {
        when(authService.login(any(), any(), any()))
            .thenThrow(new InvalidCredentialsException("invalid email or password"));

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("student@example.com", "wrong-password"))))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.message").value("invalid email or password"));
    }

    @Test
    void refresh_withInvalidOrExpiredToken_returns401ApiError() throws Exception {
        when(authService.refresh(any(), any()))
            .thenThrow(new InvalidOrExpiredTokenException("refresh token is invalid or expired"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshRequest("bad-token"))))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.message").value("refresh token is invalid or expired"));
    }

    @Test
    void requestPasswordReset_returns200WithGenericMessage_andCallsAuthServiceWithRequestIp() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password-reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new PasswordResetRequest("student@example.com"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message")
                .value("If an account exists for that email, a password reset link has been sent."));

        verify(authService).requestPasswordReset("student@example.com", "127.0.0.1");
    }

    @Test
    void requestPasswordReset_withBlankEmail_returns400AndDoesNotCallAuthService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password-reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new PasswordResetRequest(""))))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void requestPasswordReset_whenRateLimitExceeded_returns429WithSafeBodyAndNoInternalDetails() throws Exception {
        doThrow(new RateLimitExceededException("too many password reset attempts, please try again later"))
            .when(authService).requestPasswordReset("student@example.com", "127.0.0.1");

        mockMvc.perform(post("/api/v1/auth/password-reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new PasswordResetRequest("student@example.com"))))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.status").value(429))
            .andExpect(jsonPath("$.message").value("Too many requests. Please try again later."))
            .andExpect(jsonPath("$.path").value("/api/v1/auth/password-reset"));
    }

    @Test
    void confirmPasswordReset_returns204AndCallsAuthServiceWithRequestIp() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new PasswordResetConfirmRequest("raw-reset-token", "newPassword123")
                )))
            .andExpect(status().isNoContent());

        verify(authService).resetPassword("raw-reset-token", "newPassword123", "127.0.0.1");
    }

    @Test
    void confirmPasswordReset_withBlankToken_returns400AndDoesNotCallAuthService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new PasswordResetConfirmRequest("", "newPassword123"))))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void confirmPasswordReset_withShortNewPassword_returns400AndDoesNotCallAuthService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new PasswordResetConfirmRequest("raw-reset-token", "short"))))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void confirmPasswordReset_withInvalidOrExpiredToken_returns400ApiError() throws Exception {
        doThrow(new InvalidResetTokenException("password reset token is invalid or expired"))
            .when(authService).resetPassword(any(), any(), any());

        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new PasswordResetConfirmRequest("bad-token", "newPassword123")
                )))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.message").value("password reset token is invalid or expired"))
            .andExpect(jsonPath("$.path").value("/api/v1/auth/password-reset/confirm"));
    }

    @Test
    void confirmPasswordReset_whenRateLimitExceeded_returns429WithSafeBodyAndNoInternalDetails() throws Exception {
        doThrow(new RateLimitExceededException("too many password reset attempts, please try again later"))
            .when(authService).resetPassword(any(), any(), any());

        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new PasswordResetConfirmRequest("raw-reset-token", "newPassword123")
                )))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.status").value(429))
            .andExpect(jsonPath("$.message").value("Too many requests. Please try again later."));
    }

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);
        }
    }
}
