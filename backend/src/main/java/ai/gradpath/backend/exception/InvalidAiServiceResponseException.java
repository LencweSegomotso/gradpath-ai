package ai.gradpath.backend.exception;

/**
 * The AI service returned a response that was malformed, or failed one of the
 * required validation checks (invalid family code, out-of-range probability,
 * mismatched family name, non-normalised probabilities, etc.), or rejected
 * the request with an unexpected 4xx.
 */
public class InvalidAiServiceResponseException extends RuntimeException {
    public InvalidAiServiceResponseException(String message) {
        super(message);
    }
}
