package ai.gradpath.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request body for {@code POST /api/v1/career-family/predict}. */
public record CareerFamilyPredictionRequest(
    @NotBlank @Size(max = 20_000) String text
) {
}
