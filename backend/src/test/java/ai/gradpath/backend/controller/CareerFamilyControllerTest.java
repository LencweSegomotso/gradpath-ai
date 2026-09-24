package ai.gradpath.backend.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.gradpath.backend.config.CorsConfig;
import ai.gradpath.backend.dto.CareerFamilyPredictionRequest;
import ai.gradpath.backend.dto.CareerFamilyPredictionResponse;
import ai.gradpath.backend.dto.FamilyProbabilityDto;
import ai.gradpath.backend.exception.AiServiceUnavailableException;
import ai.gradpath.backend.exception.GlobalExceptionHandler;
import ai.gradpath.backend.entity.UserRole;
import ai.gradpath.backend.exception.InvalidAiServiceResponseException;
import ai.gradpath.backend.security.JwtService;
import ai.gradpath.backend.security.RestAccessDeniedHandler;
import ai.gradpath.backend.security.RestAuthenticationEntryPoint;
import ai.gradpath.backend.security.SecurityConfig;
import ai.gradpath.backend.service.AnalysisService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/**
 * Slice test for {@link CareerFamilyController} against the real M1 security
 * chain (mirroring {@code AuthControllerTest}'s approach), with only
 * {@link AnalysisService} mocked.
 */
@WebMvcTest(controllers = CareerFamilyController.class)
@Import({
    SecurityConfig.class,
    CorsConfig.class,
    JwtService.class,
    RestAuthenticationEntryPoint.class,
    RestAccessDeniedHandler.class,
    GlobalExceptionHandler.class,
    CareerFamilyControllerTest.FixedClockConfig.class
})
class CareerFamilyControllerTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AnalysisService analysisService;

    private String authHeader() {
        String token = jwtService.issueAccessToken(UUID.randomUUID(), "student@example.com", UserRole.STUDENT);
        return "Bearer " + token;
    }

    @Test
    void predict_returns200ForAuthenticatedRequest() throws Exception {
        CareerFamilyPredictionResponse response = new CareerFamilyPredictionResponse(
            "H", "Cloud / DevOps / Platform", 0.70,
            List.of(new FamilyProbabilityDto("H", "Cloud / DevOps / Platform", 0.70))
        );
        when(analysisService.predictCareerFamily("Some CV text")).thenReturn(response);

        mockMvc.perform(post("/api/v1/career-family/predict")
                .header("Authorization", authHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CareerFamilyPredictionRequest("Some CV text"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.familyCode").value("H"))
            .andExpect(jsonPath("$.familyName").value("Cloud / DevOps / Platform"))
            .andExpect(jsonPath("$.confidence").value(0.70));

        verify(analysisService).predictCareerFamily("Some CV text");
    }

    @Test
    void predict_withoutToken_returns401AndDoesNotCallAnalysisService() throws Exception {
        mockMvc.perform(post("/api/v1/career-family/predict")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CareerFamilyPredictionRequest("Some CV text"))))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(analysisService);
    }

    @Test
    void predict_withBlankText_returns400AndDoesNotCallAnalysisService() throws Exception {
        mockMvc.perform(post("/api/v1/career-family/predict")
                .header("Authorization", authHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CareerFamilyPredictionRequest("   "))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.path").value("/api/v1/career-family/predict"));

        verifyNoInteractions(analysisService);
    }

    @Test
    void predict_withOversizedText_returns400AndDoesNotCallAnalysisService() throws Exception {
        String tooLong = "a".repeat(20_001);

        mockMvc.perform(post("/api/v1/career-family/predict")
                .header("Authorization", authHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CareerFamilyPredictionRequest(tooLong))))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(analysisService);
    }

    @Test
    void predict_whenAiServiceUnavailable_returns503() throws Exception {
        when(analysisService.predictCareerFamily("Some CV text"))
            .thenThrow(new AiServiceUnavailableException("AI service is unavailable"));

        mockMvc.perform(post("/api/v1/career-family/predict")
                .header("Authorization", authHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CareerFamilyPredictionRequest("Some CV text"))))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void predict_whenAiResponseInvalid_returns502() throws Exception {
        when(analysisService.predictCareerFamily("Some CV text"))
            .thenThrow(new InvalidAiServiceResponseException("AI service returned an invalid response"));

        mockMvc.perform(post("/api/v1/career-family/predict")
                .header("Authorization", authHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CareerFamilyPredictionRequest("Some CV text"))))
            .andExpect(status().isBadGateway())
            .andExpect(jsonPath("$.status").value(502));
    }

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);
        }
    }
}
