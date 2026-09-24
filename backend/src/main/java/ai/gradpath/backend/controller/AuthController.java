package ai.gradpath.backend.controller;

import ai.gradpath.backend.dto.AuthResponse;
import ai.gradpath.backend.dto.CurrentUserResponse;
import ai.gradpath.backend.dto.LoginRequest;
import ai.gradpath.backend.dto.PasswordResetConfirmRequest;
import ai.gradpath.backend.dto.PasswordResetRequest;
import ai.gradpath.backend.dto.PasswordResetResponse;
import ai.gradpath.backend.dto.RefreshRequest;
import ai.gradpath.backend.dto.RegisterRequest;
import ai.gradpath.backend.dto.RegisterResponse;
import ai.gradpath.backend.security.GradPathUserPrincipal;
import ai.gradpath.backend.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String PASSWORD_RESET_REQUESTED_MESSAGE =
        "If an account exists for that email, a password reset link has been sent.";

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(
        @Valid @RequestBody RegisterRequest request,
        HttpServletRequest httpRequest
    ) {
        AuthService.RegisteredUser registered =
            authService.register(request.email(), request.password(), httpRequest.getRemoteAddr());

        RegisterResponse response = new RegisterResponse(
            registered.userId(), registered.email(), registered.role(), registered.status()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
        @Valid @RequestBody LoginRequest request,
        HttpServletRequest httpRequest
    ) {
        AuthService.AuthResult result =
            authService.login(request.email(), request.password(), httpRequest.getRemoteAddr());

        return ResponseEntity.ok(toAuthResponse(result));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
        @Valid @RequestBody RefreshRequest request,
        HttpServletRequest httpRequest
    ) {
        AuthService.AuthResult result =
            authService.refresh(request.refreshToken(), httpRequest.getRemoteAddr());

        return ResponseEntity.ok(toAuthResponse(result));
    }

    @PostMapping("/password-reset")
    public ResponseEntity<PasswordResetResponse> requestPasswordReset(
        @Valid @RequestBody PasswordResetRequest request,
        HttpServletRequest httpRequest
    ) {
        authService.requestPasswordReset(request.email(), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(new PasswordResetResponse(PASSWORD_RESET_REQUESTED_MESSAGE));
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(
        @Valid @RequestBody PasswordResetConfirmRequest request,
        HttpServletRequest httpRequest
    ) {
        authService.resetPassword(request.token(), request.newPassword(), httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal GradPathUserPrincipal principal) {
        authService.logout(principal.userId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<CurrentUserResponse> me(@AuthenticationPrincipal GradPathUserPrincipal principal) {
        AuthService.CurrentUser currentUser = authService.me(principal.userId());

        CurrentUserResponse response = new CurrentUserResponse(
            currentUser.userId(), currentUser.email(), currentUser.role(), currentUser.status()
        );
        return ResponseEntity.ok(response);
    }

    private AuthResponse toAuthResponse(AuthService.AuthResult result) {
        return new AuthResponse(
            result.accessToken(),
            result.expiresInSeconds(),
            result.refreshToken(),
            result.userId(),
            result.email(),
            result.role(),
            result.status()
        );
    }
}
