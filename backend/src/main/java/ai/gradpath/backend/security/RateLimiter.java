package ai.gradpath.backend.security;

public interface RateLimiter {

    /**
     * @throws IllegalArgumentException if key is null or blank
     */
    boolean tryConsume(String key);
}
