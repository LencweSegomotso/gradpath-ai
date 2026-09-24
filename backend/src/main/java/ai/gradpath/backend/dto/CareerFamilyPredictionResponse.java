package ai.gradpath.backend.dto;

import java.util.List;

/** Response body for {@code POST /api/v1/career-family/predict}. */
public record CareerFamilyPredictionResponse(
    String familyCode,
    String familyName,
    double confidence,
    List<FamilyProbabilityDto> probabilities
) {
}
