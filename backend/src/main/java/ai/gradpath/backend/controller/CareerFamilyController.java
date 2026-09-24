package ai.gradpath.backend.controller;

import ai.gradpath.backend.dto.CareerFamilyPredictionRequest;
import ai.gradpath.backend.dto.CareerFamilyPredictionResponse;
import ai.gradpath.backend.service.AnalysisService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/career-family")
public class CareerFamilyController {

    private final AnalysisService analysisService;

    public CareerFamilyController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @PostMapping("/predict")
    public ResponseEntity<CareerFamilyPredictionResponse> predict(
        @Valid @RequestBody CareerFamilyPredictionRequest request
    ) {
        return ResponseEntity.ok(analysisService.predictCareerFamily(request.text()));
    }
}
