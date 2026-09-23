from pydantic import BaseModel, Field, field_validator

MAX_TEXT_LENGTH = 20_000


class PredictionRequest(BaseModel):
    text: str = Field(..., max_length=MAX_TEXT_LENGTH)

    @field_validator("text")
    @classmethod
    def text_must_not_be_blank(cls, value: str) -> str:
        if value.strip() == "":
            raise ValueError("text must not be blank")
        return value


class FamilyProbability(BaseModel):
    family_code: str
    family_name: str
    probability: float


class PredictionResponse(BaseModel):
    family_code: str
    family_name: str
    confidence: float
    probabilities: list[FamilyProbability]


class ClassifierHealthResponse(BaseModel):
    classifier_loaded: bool
    model_version: str | None = None
