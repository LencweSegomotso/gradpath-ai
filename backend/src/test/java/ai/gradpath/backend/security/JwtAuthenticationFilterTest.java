package ai.gradpath.backend.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ai.gradpath.backend.entity.UserRole;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock
    private JwtService jwtService;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @Mock
    private FilterChain filterChain;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter(jwtService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void doFilterInternal_setsAuthentication_whenTokenIsValid() throws Exception {
        UUID userId = UUID.randomUUID();
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn(userId.toString());
        when(claims.get("email", String.class)).thenReturn("student@example.com");
        when(claims.get("role", String.class)).thenReturn("STUDENT");

        when(request.getHeader("Authorization")).thenReturn("Bearer valid-token");
        when(jwtService.parseAndValidate("valid-token")).thenReturn(Optional.of(claims));

        filter.doFilterInternal(request, response, filterChain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        GradPathUserPrincipal principal = (GradPathUserPrincipal) authentication.getPrincipal();
        assertEquals(userId, principal.userId());
        assertEquals("student@example.com", principal.email());
        assertEquals(UserRole.STUDENT, principal.role());
        assertTrue(authentication.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .anyMatch("ROLE_STUDENT"::equals));
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_leavesContextEmpty_whenAuthorizationHeaderIsMissing() throws Exception {
        when(request.getHeader("Authorization")).thenReturn(null);

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_leavesContextEmpty_whenHeaderDoesNotStartWithBearer() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Basic dXNlcjpwYXNz");

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_leavesContextEmpty_whenBearerTokenIsBlank() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer    ");

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_leavesContextEmpty_whenTokenIsInvalidOrExpired() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer bad-token");
        when(jwtService.parseAndValidate("bad-token")).thenReturn(Optional.empty());

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_leavesContextEmpty_whenSubjectClaimIsNotAValidUuid() throws Exception {
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("not-a-uuid");

        when(request.getHeader("Authorization")).thenReturn("Bearer token");
        when(jwtService.parseAndValidate("token")).thenReturn(Optional.of(claims));

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_leavesContextEmpty_whenRoleClaimIsUnrecognized() throws Exception {
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn(UUID.randomUUID().toString());
        when(claims.get("email", String.class)).thenReturn("student@example.com");
        when(claims.get("role", String.class)).thenReturn("NOT_A_ROLE");

        when(request.getHeader("Authorization")).thenReturn("Bearer token");
        when(jwtService.parseAndValidate("token")).thenReturn(Optional.of(claims));

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_leavesContextEmpty_whenRoleClaimIsMissing() throws Exception {
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn(UUID.randomUUID().toString());
        when(claims.get("email", String.class)).thenReturn("student@example.com");
        when(claims.get("role", String.class)).thenReturn(null);

        when(request.getHeader("Authorization")).thenReturn("Bearer token");
        when(jwtService.parseAndValidate("token")).thenReturn(Optional.of(claims));

        filter.doFilterInternal(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void constructor_throwsIllegalStateException_whenJwtServiceIsNull() {
        assertThrows(IllegalStateException.class, () -> new JwtAuthenticationFilter(null));
    }
}
