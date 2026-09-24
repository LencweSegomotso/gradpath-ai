package ai.gradpath.backend.service;

import ai.gradpath.backend.dto.CareerFamilyPredictionResponse;
import ai.gradpath.backend.dto.FamilyProbabilityDto;
import ai.gradpath.backend.exception.AiServiceUnavailableException;
import ai.gradpath.backend.exception.InvalidAiServiceResponseException;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * The single backend component allowed to call the FastAPI AI service
 * (IMPLEMENTATION_PLAN.md Section 5: "the Analysis service is the only
 * backend component allowed to call the FastAPI AI service; it validates
 * AI-service responses before persisting"). Every future AI-service call
 * (career-family prediction today, CV/job matching later) is added as a
 * method on this class, not a separate caller.
 */
@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    // Tolerance for floating-point comparisons of probabilities against 1.0
    // and confidence against its family's own listed probability. 1e-6 is
    // comfortably tighter than any rounding error a well-behaved classifier
    // response should exhibit, while not rejecting valid float64 arithmetic.
    private static final double PROBABILITY_TOLERANCE = 1e-6;

    private static final Map<String, String> FAMILY_NAMES = Map.of(
        "S", "Software Development",
        "T", "Data & AI",
        "H", "Cloud / DevOps / Platform",
        "I", "Cybersecurity",
        "J", "Network / Systems",
        "K", "QA / Test Automation",
        "L", "Business / Systems Analysis"
    );

    private static final Set<String> FAMILY_CODES = FAMILY_NAMES.keySet();

    private final RestClient aiServiceRestClient;

    public AnalysisService(RestClient aiServiceRestClient) {
        if (aiServiceRestClient == null) {
            throw new IllegalStateException("aiServiceRestClient must not be null");
        }
        this.aiServiceRestClient = aiServiceRestClient;
    }

    /** Raw FastAPI request body for {@code POST /api/v1/career-family/predict}. */
    private record AiPredictionRequestBody(String text) {
    }

    /** Raw FastAPI response, deserialized with nullable boxed types so a
     * missing/null JSON field is rejected rather than silently defaulting. */
    private record RawFamilyProbability(
        @JsonProperty("family_code") String familyCode,
        @JsonProperty("family_name") String familyName,
        @JsonProperty("probability") Double probability
    ) {
    }

    private record RawCareerFamilyPrediction(
        @JsonProperty("family_code") String familyCode,
        @JsonProperty("family_name") String familyName,
        @JsonProperty("confidence") Double confidence,
        @JsonProperty("probabilities") List<RawFamilyProbability> probabilities
    ) {
    }

    public CareerFamilyPredictionResponse predictCareerFamily(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("text must not be blank");
        }
        if (text.length() > 20_000) {
            throw new IllegalArgumentException("text must not exceed 20000 characters");
        }

        long start = System.nanoTime();
        RawCareerFamilyPrediction raw = callAiService(text);
        long latencyMs = (System.nanoTime() - start) / 1_000_000;

        CareerFamilyPredictionResponse response = validateAndMap(raw);

        log.info(
            "career-family prediction: familyCode={} confidence={} latencyMs={}",
            response.familyCode(), response.confidence(), latencyMs
        );

        return response;
    }

    private RawCareerFamilyPrediction callAiService(String text) {
        try {
            return aiServiceRestClient.post()
                .uri("/api/v1/career-family/predict")
                .body(new AiPredictionRequestBody(text))
                .retrieve()
                .body(RawCareerFamilyPrediction.class);
        } catch (HttpServerErrorException e) {
            throw new AiServiceUnavailableException("AI service returned an upstream server error");
        } catch (ResourceAccessException e) {
            throw new AiServiceUnavailableException("AI service is unavailable");
        } catch (HttpClientErrorException e) {
            throw new InvalidAiServiceResponseException("AI service rejected the request unexpectedly");
        } catch (RestClientException e) {
            // Covers malformed/unparseable response bodies and any other
            // unclassified client-side failure on an otherwise-successful
            // exchange - an invalid response, not an unavailable service.
            throw new InvalidAiServiceResponseException("AI service returned an invalid response");
        }
    }

    private CareerFamilyPredictionResponse validateAndMap(RawCareerFamilyPrediction raw) {
        if (raw == null) {
            throw new InvalidAiServiceResponseException("AI service returned an empty response");
        }
        if (raw.probabilities() == null || raw.probabilities().size() != 7) {
            throw new InvalidAiServiceResponseException("AI service response did not include exactly 7 probabilities");
        }

        Map<String, Double> probabilityByCode = new HashMap<>();
        for (RawFamilyProbability entry : raw.probabilities()) {
            if (entry == null) {
                throw new InvalidAiServiceResponseException("AI service response contained a null probability entry");
            }
            validateFamilyCodeAndName(entry.familyCode(), entry.familyName());
            double probability = requireFiniteInRange(entry.probability(), "probability");

            if (probabilityByCode.containsKey(entry.familyCode())) {
                throw new InvalidAiServiceResponseException("AI service response listed a duplicate family code");
            }
            probabilityByCode.put(entry.familyCode(), probability);
        }

        if (!probabilityByCode.keySet().equals(FAMILY_CODES)) {
            throw new InvalidAiServiceResponseException("AI service response did not cover all seven families exactly once");
        }

        double sum = probabilityByCode.values().stream().mapToDouble(Double::doubleValue).sum();
        if (Math.abs(sum - 1.0) > PROBABILITY_TOLERANCE) {
            throw new InvalidAiServiceResponseException("AI service response probabilities did not sum to 1");
        }

        validateFamilyCodeAndName(raw.familyCode(), raw.familyName());
        double confidence = requireFiniteInRange(raw.confidence(), "confidence");

        Double predictedFamilyProbability = probabilityByCode.get(raw.familyCode());
        if (Math.abs(confidence - predictedFamilyProbability) > PROBABILITY_TOLERANCE) {
            throw new InvalidAiServiceResponseException(
                "AI service confidence did not match the predicted family's own probability"
            );
        }

        List<FamilyProbabilityDto> probabilities = raw.probabilities().stream()
            .map(entry -> new FamilyProbabilityDto(
                entry.familyCode(), entry.familyName(), entry.probability()
            ))
            .toList();

        return new CareerFamilyPredictionResponse(raw.familyCode(), raw.familyName(), confidence, probabilities);
    }

    private void validateFamilyCodeAndName(String familyCode, String familyName) {
        if (familyCode == null || !FAMILY_CODES.contains(familyCode)) {
            throw new InvalidAiServiceResponseException("AI service response contained an invalid family code");
        }
        if (!FAMILY_NAMES.get(familyCode).equals(familyName)) {
            throw new InvalidAiServiceResponseException("AI service response family name did not match its code");
        }
    }

    private double requireFiniteInRange(Double value, String fieldName) {
        if (value == null) {
            throw new InvalidAiServiceResponseException("AI service response was missing " + fieldName);
        }
        double primitive = value;
        if (!Double.isFinite(primitive) || primitive < 0.0 || primitive > 1.0) {
            throw new InvalidAiServiceResponseException("AI service response " + fieldName + " was out of range");
        }
        return primitive;
    }
}
