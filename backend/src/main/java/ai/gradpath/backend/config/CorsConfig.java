package ai.gradpath.backend.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Baseline, environment-specific CORS configuration for M1. Allowed origins
 * come from {@code app.cors.allowed-origins} (comma-separated), defaulting
 * to the local frontend dev server only. Per CLAUDE.md security rules 12-13,
 * a wildcard origin is rejected outright, in any environment. The final
 * production-domain audit/lockdown is M7 (IMPLEMENTATION_PLAN.md Section
 * 19.3) — that milestone changes the configured value, not this class.
 */
@Configuration
public class CorsConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
        @Value("${app.cors.allowed-origins:http://localhost:5173}") String[] allowedOrigins
    ) {
        List<String> origins = Arrays.asList(allowedOrigins);
        if (origins.contains("*")) {
            throw new IllegalStateException("app.cors.allowed-origins must not contain a wildcard origin");
        }

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
