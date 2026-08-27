package ai.gradpath.backend.security;

import ai.gradpath.backend.dto.ApiError;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * Writes the shared {@link ApiError} JSON envelope for any request that
 * reaches a protected route without a valid authenticated principal.
 * Invoked by Spring Security's filter chain itself, before the
 * {@code DispatcherServlet} — a {@code @ControllerAdvice} cannot intercept
 * this case, so the consistent error format is produced here instead.
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final String SAFE_MESSAGE = "Authentication is required to access this resource.";

    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper, Clock clock) {
        if (objectMapper == null) {
            throw new IllegalStateException("objectMapper must not be null");
        }
        if (clock == null) {
            throw new IllegalStateException("clock must not be null");
        }
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public void commence(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException authException
    ) throws IOException {
        ApiError body = new ApiError(
            clock.instant(),
            HttpStatus.UNAUTHORIZED.value(),
            HttpStatus.UNAUTHORIZED.getReasonPhrase(),
            SAFE_MESSAGE,
            request.getRequestURI()
        );

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
