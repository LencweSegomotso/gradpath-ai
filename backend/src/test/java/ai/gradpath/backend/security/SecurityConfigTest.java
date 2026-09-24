package ai.gradpath.backend.security;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.gradpath.backend.config.ClockConfig;
import ai.gradpath.backend.config.CorsConfig;
import ai.gradpath.backend.entity.UserRole;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Slice test for the assembled M1 security filter chain: {@link SecurityConfig},
 * {@link CorsConfig}, {@link JwtAuthenticationFilter}, {@link JwtService},
 * {@link RestAuthenticationEntryPoint}, and {@link RestAccessDeniedHandler}
 * wired together exactly as {@code SecurityConfig.filterChain} assembles them.
 * No {@code AuthController} exists yet, so a minimal test-only controller
 * ({@link TestController}) stands in for a protected/role-restricted route.
 */
@WebMvcTest(controllers = SecurityConfigTest.TestController.class)
@Import({
    SecurityConfig.class,
    CorsConfig.class,
    ClockConfig.class,
    JwtService.class,
    RestAuthenticationEntryPoint.class,
    RestAccessDeniedHandler.class,
    SecurityConfigTest.TestController.class
})
class SecurityConfigTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";
    private static final String DISALLOWED_ORIGIN = "https://evil.example.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private SecurityFilterChain securityFilterChain;

    @Test
    void actuatorHealth_isNotBlockedByAuthentication() throws Exception {
        // No actuator handler is registered in this slice, so a genuinely
        // permitted path 404s (no matching handler) rather than 200. The
        // point of this assertion is that it is NOT 401/403 — that would
        // mean SecurityConfig no longer treats this path as public.
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isNotFound());
    }

    @Test
    void authRegisterLoginRefresh_areNotBlockedByAuthentication() throws Exception {
        // Same reasoning: AuthController does not exist yet, so 404 (no
        // handler) is expected here too; a 401 would mean SecurityConfig no
        // longer treats these provisional routes as public.
        mockMvc.perform(post("/api/v1/auth/register")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/auth/login")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isNotFound());
    }

    @Test
    void authPasswordReset_isNotBlockedByAuthentication() throws Exception {
        // Same reasoning as above: 404 (no handler in this slice) rather
        // than 401 confirms SecurityConfig treats these routes as public.
        mockMvc.perform(post("/api/v1/auth/password-reset")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")).andExpect(status().isNotFound());
    }

    @Test
    void protectedRoute_withoutToken_returns401WithApiErrorEnvelope() throws Exception {
        mockMvc.perform(get("/api/v1/test/protected"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.error").value("Unauthorized"))
            .andExpect(jsonPath("$.message").value("Authentication is required to access this resource."))
            .andExpect(jsonPath("$.path").value("/api/v1/test/protected"))
            .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void protectedRoute_withInvalidToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/test/protected")
                .header("Authorization", "Bearer not-a-real-jwt"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedRoute_withValidToken_returns200() throws Exception {
        String token = jwtService.issueAccessToken(UUID.randomUUID(), "student@example.com", UserRole.STUDENT);

        mockMvc.perform(get("/api/v1/test/protected")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(content().string("ok"));
    }

    @Test
    void adminOnlyRoute_withInsufficientRole_returns403WithApiErrorEnvelope() throws Exception {
        String token = jwtService.issueAccessToken(UUID.randomUUID(), "student@example.com", UserRole.STUDENT);

        mockMvc.perform(get("/api/v1/test/admin-only")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.error").value("Forbidden"))
            .andExpect(jsonPath("$.message").value("You do not have permission to access this resource."))
            .andExpect(jsonPath("$.path").value("/api/v1/test/admin-only"));
    }

    @Test
    void adminOnlyRoute_withSufficientRole_returns200() throws Exception {
        String token = jwtService.issueAccessToken(UUID.randomUUID(), "admin@example.com", UserRole.ADMIN);

        mockMvc.perform(get("/api/v1/test/admin-only")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());
    }

    @Test
    void corsPreflight_fromAllowedOrigin_succeeds() throws Exception {
        mockMvc.perform(options("/api/v1/test/protected")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Access-Control-Request-Method", "GET"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN));
    }

    @Test
    void corsPreflight_fromDisallowedOrigin_isRejected() throws Exception {
        mockMvc.perform(options("/api/v1/test/protected")
                .header("Origin", DISALLOWED_ORIGIN)
                .header("Access-Control-Request-Method", "GET"))
            .andExpect(status().isForbidden());
    }

    @Test
    void jwtAuthenticationFilter_isWiredIntoTheChain() {
        boolean present = securityFilterChain.getFilters().stream()
            .anyMatch(JwtAuthenticationFilter.class::isInstance);

        assertTrue(present);
    }

    @RestController
    @RequestMapping("/api/v1/test")
    static class TestController {

        @GetMapping("/protected")
        String protectedRoute() {
            return "ok";
        }

        @GetMapping("/admin-only")
        @PreAuthorize("hasRole('ADMIN')")
        String adminOnly() {
            return "ok";
        }
    }
}
