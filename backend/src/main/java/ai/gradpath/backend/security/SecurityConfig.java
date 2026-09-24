package ai.gradpath.backend.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * M1: stateless JWT authentication. Public routes are limited to the health
 * check and the auth endpoints that must work without an existing session
 * (register/login/refresh/password-reset); every other route requires a
 * valid access token. {@link JwtAuthenticationFilter} populates the
 * security context from the bearer token; {@link RestAuthenticationEntryPoint} and
 * {@link RestAccessDeniedHandler} produce the shared JSON error envelope
 * for 401/403 instead of Spring Security's default responses.
 * {@code @EnableMethodSecurity} is enabled here for {@code @PreAuthorize}
 * role checks added by later milestones.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(
        HttpSecurity http,
        JwtService jwtService,
        RestAuthenticationEntryPoint restAuthenticationEntryPoint,
        RestAccessDeniedHandler restAccessDeniedHandler,
        CorsConfigurationSource corsConfigurationSource
    ) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            // Stateless JWT API: no server-side session, so CSRF tokens
            // (which protect cookie-based session auth) do not apply here.
            // SECURITY FOLLOW-UP (must be resolved before this area is
            // considered complete): IMPLEMENTATION_PLAN.md Section 7 plans
            // to deliver the refresh token as an httpOnly secure cookie.
            // The moment that cookie is implemented, this CSRF disablement
            // must be explicitly revisited — decide and test the cookie's
            // SameSite, Secure, HttpOnly, and Path attributes, and the CSRF
            // strategy specifically for the refresh endpoint, before relying
            // on browser-attached credentials anywhere in this API.
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // PROVISIONAL M1 route conventions, not verified contractual
                // paths (no AuthController exists yet — see IMPLEMENTATION_
                // PLAN.md Section 11's /api/v1/... versioning rule for the
                // convention these follow). When AuthController is built,
                // reconcile these matchers with its actual mappings — update
                // this list to match the controller, never the other way
                // around. /api/v1/auth/logout and /api/v1/auth/me are
                // deliberately NOT listed here: AuthService.logout(UUID) and
                // AuthService.me(UUID) both require an already-resolved
                // userId, so both must stay behind anyRequest().authenticated().
                .requestMatchers(
                    "/actuator/health",
                    "/api/v1/auth/register",
                    "/api/v1/auth/login",
                    "/api/v1/auth/refresh",
                    "/api/v1/auth/password-reset",
                    "/api/v1/auth/password-reset/confirm"
                ).permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(restAuthenticationEntryPoint)
                .accessDeniedHandler(restAccessDeniedHandler))
            .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
