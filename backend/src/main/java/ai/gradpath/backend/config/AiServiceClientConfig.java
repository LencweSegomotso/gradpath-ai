package ai.gradpath.backend.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Configures the internal HTTP client used to reach the FastAPI AI service.
 * Per IMPLEMENTATION_PLAN.md Section 5, this bean only builds the client;
 * {@link ai.gradpath.backend.service.AnalysisService} is the sole component
 * that uses it to call the AI service and validate its responses.
 */
@Configuration
public class AiServiceClientConfig {

    @Bean
    public RestClient aiServiceRestClient(
        @Value("${app.ai-service.base-url:http://localhost:8000}") String baseUrl,
        @Value("${app.ai-service.connect-timeout-ms:2000}") int connectTimeoutMs,
        @Value("${app.ai-service.read-timeout-ms:5000}") int readTimeoutMs
    ) {
        if (connectTimeoutMs <= 0) {
            throw new IllegalStateException("app.ai-service.connect-timeout-ms must be positive");
        }
        if (readTimeoutMs <= 0) {
            throw new IllegalStateException("app.ai-service.read-timeout-ms must be positive");
        }

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        return RestClient.builder()
            .baseUrl(baseUrl)
            .requestFactory(requestFactory)
            .build();
    }
}
