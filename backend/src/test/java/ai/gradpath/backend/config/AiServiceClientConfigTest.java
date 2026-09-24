package ai.gradpath.backend.config;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class AiServiceClientConfigTest {

    private final AiServiceClientConfig config = new AiServiceClientConfig();

    @Test
    void rejectsZeroConnectTimeout() {
        assertThrows(IllegalStateException.class,
            () -> config.aiServiceRestClient("http://localhost:8000", 0, 5000));
    }

    @Test
    void rejectsNegativeConnectTimeout() {
        assertThrows(IllegalStateException.class,
            () -> config.aiServiceRestClient("http://localhost:8000", -1, 5000));
    }

    @Test
    void rejectsZeroReadTimeout() {
        assertThrows(IllegalStateException.class,
            () -> config.aiServiceRestClient("http://localhost:8000", 2000, 0));
    }

    @Test
    void rejectsNegativeReadTimeout() {
        assertThrows(IllegalStateException.class,
            () -> config.aiServiceRestClient("http://localhost:8000", 2000, -1));
    }

    @Test
    void acceptsPositiveTimeouts() {
        config.aiServiceRestClient("http://localhost:8000", 2000, 5000);
    }
}
