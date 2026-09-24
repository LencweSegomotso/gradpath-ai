package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ai.gradpath.backend.dto.CareerFamilyPredictionResponse;
import ai.gradpath.backend.dto.FamilyProbabilityDto;
import ai.gradpath.backend.exception.AiServiceUnavailableException;
import ai.gradpath.backend.exception.InvalidAiServiceResponseException;
import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AnalysisServiceTest {

    private static final String PREDICT_URI = "http://localhost:8000/api/v1/career-family/predict";

    private MockRestServiceServer mockServer;
    private AnalysisService analysisService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8000");
        mockServer = MockRestServiceServer.bindTo(builder).build();
        analysisService = new AnalysisService(builder.build());
    }

    private static final String VALID_RESPONSE = """
        {
          "family_code": "H",
          "family_name": "Cloud / DevOps / Platform",
          "confidence": 0.70,
          "probabilities": [
            {"family_code": "S", "family_name": "Software Development", "probability": 0.05},
            {"family_code": "T", "family_name": "Data & AI", "probability": 0.05},
            {"family_code": "H", "family_name": "Cloud / DevOps / Platform", "probability": 0.70},
            {"family_code": "I", "family_name": "Cybersecurity", "probability": 0.05},
            {"family_code": "J", "family_name": "Network / Systems", "probability": 0.05},
            {"family_code": "K", "family_name": "QA / Test Automation", "probability": 0.05},
            {"family_code": "L", "family_name": "Business / Systems Analysis", "probability": 0.05}
          ]
        }
        """;

    @Test
    void predictReturnsMappedResponseOnSuccess() {
        mockServer.expect(requestTo(PREDICT_URI))
            .andExpect(method(HttpMethod.POST))
            .andExpect(jsonPath("$.text").value("some CV text"))
            .andRespond(withSuccess(VALID_RESPONSE, MediaType.APPLICATION_JSON));

        CareerFamilyPredictionResponse response = analysisService.predictCareerFamily("some CV text");

        assertEquals("H", response.familyCode());
        assertEquals("Cloud / DevOps / Platform", response.familyName());
        assertEquals(0.70, response.confidence());
        assertEquals(7, response.probabilities().size());

        Set<String> returnedCodes = response.probabilities().stream()
            .map(FamilyProbabilityDto::familyCode)
            .collect(Collectors.toSet());
        assertEquals(Set.of("S", "T", "H", "I", "J", "K", "L"), returnedCodes);

        FamilyProbabilityDto hEntry = response.probabilities().stream()
            .filter(p -> p.familyCode().equals("H"))
            .findFirst()
            .orElseThrow();
        assertEquals("Cloud / DevOps / Platform", hEntry.familyName());
        assertEquals(0.70, hEntry.probability());

        mockServer.verify();
    }

    @Test
    void predictRejectsBlankTextWithoutCallingAiService() {
        assertThrows(IllegalArgumentException.class, () -> analysisService.predictCareerFamily("   "));
        mockServer.verify();
    }

    @Test
    void predictRejectsOversizedTextWithoutCallingAiService() {
        String tooLong = "a".repeat(20_001);
        assertThrows(IllegalArgumentException.class, () -> analysisService.predictCareerFamily(tooLong));
        mockServer.verify();
    }

    @Test
    void predictThrowsUnavailableOnConnectionFailure() {
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(request -> {
                throw new IOException("simulated timeout");
            });

        assertThrows(AiServiceUnavailableException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsUnavailableOnUpstream5xx() {
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThrows(AiServiceUnavailableException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseOnUnexpectedUpstream4xx() {
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseOnMalformedJson() {
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess("{ this is not valid json", MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseForUnknownFamilyCode() {
        String body = """
            {
              "family_code": "X",
              "family_name": "Cloud / DevOps / Platform",
              "confidence": 0.70,
              "probabilities": [
                {"family_code": "S", "family_name": "Software Development", "probability": 0.05},
                {"family_code": "T", "family_name": "Data & AI", "probability": 0.05},
                {"family_code": "H", "family_name": "Cloud / DevOps / Platform", "probability": 0.70},
                {"family_code": "I", "family_name": "Cybersecurity", "probability": 0.05},
                {"family_code": "J", "family_name": "Network / Systems", "probability": 0.05},
                {"family_code": "K", "family_name": "QA / Test Automation", "probability": 0.05},
                {"family_code": "L", "family_name": "Business / Systems Analysis", "probability": 0.05}
              ]
            }
            """;
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenFamilyNameDoesNotMatchCode() {
        String body = """
            {
              "family_code": "H",
              "family_name": "Data & AI",
              "confidence": 0.70,
              "probabilities": [
                {"family_code": "S", "family_name": "Software Development", "probability": 0.05},
                {"family_code": "T", "family_name": "Data & AI", "probability": 0.05},
                {"family_code": "H", "family_name": "Cloud / DevOps / Platform", "probability": 0.70},
                {"family_code": "I", "family_name": "Cybersecurity", "probability": 0.05},
                {"family_code": "J", "family_name": "Network / Systems", "probability": 0.05},
                {"family_code": "K", "family_name": "QA / Test Automation", "probability": 0.05},
                {"family_code": "L", "family_name": "Business / Systems Analysis", "probability": 0.05}
              ]
            }
            """;
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenMissingAFamily() {
        String body = """
            {
              "family_code": "H",
              "family_name": "Cloud / DevOps / Platform",
              "confidence": 0.83,
              "probabilities": [
                {"family_code": "S", "family_name": "Software Development", "probability": 0.05},
                {"family_code": "T", "family_name": "Data & AI", "probability": 0.05},
                {"family_code": "H", "family_name": "Cloud / DevOps / Platform", "probability": 0.83},
                {"family_code": "I", "family_name": "Cybersecurity", "probability": 0.03},
                {"family_code": "J", "family_name": "Network / Systems", "probability": 0.02},
                {"family_code": "K", "family_name": "QA / Test Automation", "probability": 0.02}
              ]
            }
            """;
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenFamilyCodeIsDuplicated() {
        String body = """
            {
              "family_code": "H",
              "family_name": "Cloud / DevOps / Platform",
              "confidence": 0.70,
              "probabilities": [
                {"family_code": "S", "family_name": "Software Development", "probability": 0.05},
                {"family_code": "S", "family_name": "Software Development", "probability": 0.05},
                {"family_code": "H", "family_name": "Cloud / DevOps / Platform", "probability": 0.70},
                {"family_code": "I", "family_name": "Cybersecurity", "probability": 0.05},
                {"family_code": "J", "family_name": "Network / Systems", "probability": 0.05},
                {"family_code": "K", "family_name": "QA / Test Automation", "probability": 0.05},
                {"family_code": "L", "family_name": "Business / Systems Analysis", "probability": 0.05}
              ]
            }
            """;
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenProbabilitiesDoNotSumToOne() {
        String body = VALID_RESPONSE.replace("\"probability\": 0.70", "\"probability\": 0.20");
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenConfidenceDoesNotMatchPredictedFamilyProbability() {
        String body = VALID_RESPONSE.replace("\"confidence\": 0.70", "\"confidence\": 0.99");
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenConfidenceIsNull() {
        String body = VALID_RESPONSE.replace("\"confidence\": 0.70,", "\"confidence\": null,");
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenAProbabilityIsNull() {
        String body = VALID_RESPONSE.replace(
            "{\"family_code\": \"S\", \"family_name\": \"Software Development\", \"probability\": 0.05}",
            "{\"family_code\": \"S\", \"family_name\": \"Software Development\", \"probability\": null}"
        );
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenAProbabilityIsOutOfRange() {
        String body = VALID_RESPONSE.replace("\"probability\": 0.70", "\"probability\": 1.50");
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenAProbabilityListEntryIsNull() {
        String body = """
            {
              "family_code": "H",
              "family_name": "Cloud / DevOps / Platform",
              "confidence": 0.70,
              "probabilities": [
                null,
                {"family_code": "T", "family_name": "Data & AI", "probability": 0.05},
                {"family_code": "H", "family_name": "Cloud / DevOps / Platform", "probability": 0.70},
                {"family_code": "I", "family_name": "Cybersecurity", "probability": 0.05},
                {"family_code": "J", "family_name": "Network / Systems", "probability": 0.05},
                {"family_code": "K", "family_name": "QA / Test Automation", "probability": 0.05},
                {"family_code": "L", "family_name": "Business / Systems Analysis", "probability": 0.05}
              ]
            }
            """;
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenBodyIsNull() {
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess("null", MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenBodyIsEmpty() {
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenConfidenceFieldIsEntirelyMissing() {
        String body = """
            {
              "family_code": "H",
              "family_name": "Cloud / DevOps / Platform",
              "probabilities": [
                {"family_code": "S", "family_name": "Software Development", "probability": 0.05},
                {"family_code": "T", "family_name": "Data & AI", "probability": 0.05},
                {"family_code": "H", "family_name": "Cloud / DevOps / Platform", "probability": 0.70},
                {"family_code": "I", "family_name": "Cybersecurity", "probability": 0.05},
                {"family_code": "J", "family_name": "Network / Systems", "probability": 0.05},
                {"family_code": "K", "family_name": "QA / Test Automation", "probability": 0.05},
                {"family_code": "L", "family_name": "Business / Systems Analysis", "probability": 0.05}
              ]
            }
            """;
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenAProbabilityIsNonFinite() {
        // 1e400 overflows a Java double to Infinity while still being valid JSON.
        String body = VALID_RESPONSE.replace("\"probability\": 0.70", "\"probability\": 1e400");
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }

    @Test
    void predictThrowsInvalidResponseWhenConfidenceIsOutOfRange() {
        String body = VALID_RESPONSE.replace("\"confidence\": 0.70", "\"confidence\": 1.50");
        mockServer.expect(requestTo(PREDICT_URI))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(InvalidAiServiceResponseException.class, () -> analysisService.predictCareerFamily("text"));
    }
}
