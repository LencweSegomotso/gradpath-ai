package ai.gradpath.backend.dto;

/** One career family's predicted probability, within {@code CareerFamilyPredictionResponse}. */
public record FamilyProbabilityDto(
    String familyCode,
    String familyName,
    double probability
) {
}
