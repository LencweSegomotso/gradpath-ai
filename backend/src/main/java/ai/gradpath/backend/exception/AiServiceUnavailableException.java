package ai.gradpath.backend.exception;

/** The AI service could not be reached, timed out, or returned an upstream 5xx error. */
public class AiServiceUnavailableException extends RuntimeException {
    public AiServiceUnavailableException(String message) {
        super(message);
    }
}
