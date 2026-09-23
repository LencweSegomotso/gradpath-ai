from fastapi import APIRouter, HTTPException, Request

from app.career_family.model import predict_career_family
from app.schemas.career_family import (
    ClassifierHealthResponse,
    PredictionRequest,
    PredictionResponse,
)

router = APIRouter(prefix="/api/v1/career-family", tags=["career-family"])


@router.post("/predict", response_model=PredictionResponse)
def predict(payload: PredictionRequest, request: Request) -> PredictionResponse:
    classifier = getattr(request.app.state, "career_family_classifier", None)
    if classifier is None:
        raise HTTPException(status_code=503, detail="career-family classifier is not loaded")
    return predict_career_family(classifier, payload.text)


@router.get("/health", response_model=ClassifierHealthResponse)
def classifier_health(request: Request) -> ClassifierHealthResponse:
    classifier = getattr(request.app.state, "career_family_classifier", None)
    return ClassifierHealthResponse(
        classifier_loaded=classifier is not None,
        model_version=classifier.model_version if classifier is not None else None,
    )
