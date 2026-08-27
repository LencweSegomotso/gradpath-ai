package ai.gradpath.backend.security;

import ai.gradpath.backend.dto.ApiError;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Writes the shared {@link ApiError} JSON envelope for any request from an
 * authenticated principal that lacks the required role/authority. Invoked
 * by Spring Security's filter chain itself, before the
 * {@code DispatcherServlet} — a {@code @ControllerAdvice} cannot intercept
 * this case, so the consistent error format is produced here instead. This
 * handler only ever fires for authorization (role/permission) failures; it
 * has no role in handling business exceptions from a controller/service.
 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private static final String SAFE_MESSAGE = "You do not have permission to access this resource.";

    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RestAccessDeniedHandler(ObjectMapper objectMapper, Clock clock) {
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
    public void handle(
        HttpServletRequest request,
        HttpServletResponse response,
        AccessDeniedException accessDeniedException
    ) throws IOException {
        ApiError body = new ApiError(
            clock.instant(),
            HttpStatus.FORBIDDEN.value(),
            HttpStatus.FORBIDDEN.getReasonPhrase(),
            SAFE_MESSAGE,
            request.getRequestURI()
        );

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
