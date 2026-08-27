package ai.gradpath.backend.security;

import ai.gradpath.backend.entity.UserRole;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates each request from its {@code Authorization: Bearer} access
 * token, if present and valid. Never rejects a request itself — a missing,
 * malformed, or expired token simply leaves the security context empty, so
 * the authorization stage (Spring Security's access decision, backed by the
 * configured {@code AuthenticationEntryPoint}) makes the actual allow/deny
 * call for protected routes.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        if (jwtService == null) {
            throw new IllegalStateException("jwtService must not be null");
        }
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
        @NonNull HttpServletRequest request,
        @NonNull HttpServletResponse response,
        @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        extractToken(request)
            .flatMap(jwtService::parseAndValidate)
            .flatMap(this::toAuthentication)
            .ifPresent(authentication -> SecurityContextHolder.getContext().setAuthentication(authentication));

        filterChain.doFilter(request, response);
    }

    private Optional<String> extractToken(HttpServletRequest request) {
        String header = request.getHeader(AUTHORIZATION_HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return Optional.empty();
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? Optional.empty() : Optional.of(token);
    }

    private Optional<UsernamePasswordAuthenticationToken> toAuthentication(Claims claims) {
        UUID userId;
        try {
            userId = UUID.fromString(claims.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }

        String email = claims.get("email", String.class);
        String roleClaim = claims.get("role", String.class);
        UserRole role;
        try {
            role = UserRole.valueOf(roleClaim);
        } catch (IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }

        GradPathUserPrincipal principal = new GradPathUserPrincipal(userId, email, role);
        List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
        return Optional.of(new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }
}
