import hashlib
from dataclasses import dataclass
from pathlib import Path

import joblib
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.neural_network import MLPClassifier
from sklearn.preprocessing import LabelEncoder

from app.nlp.text_cleaning import global_leakage_removal
from app.schemas.career_family import FamilyProbability, PredictionResponse

FAMILY_NAMES = {
    "S": "Software Development",
    "T": "Data & AI",
    "H": "Cloud / DevOps / Platform",
    "I": "Cybersecurity",
    "J": "Network / Systems",
    "K": "QA / Test Automation",
    "L": "Business / Systems Analysis",
}

FAMILY_ORDER = ["S", "T", "H", "I", "J", "K", "L"]

# Resolved relative to this file (the AI-service source tree), never the
# process's current working directory, so it is correct regardless of where
# uvicorn/pytest is launched from.
DEFAULT_MODEL_DIR = (
    Path(__file__).resolve().parent.parent.parent / "models" / "career-family-classifier"
)


class ModelLoadError(RuntimeError):
    """Raised when the career-family classifier artifacts cannot be loaded."""


@dataclass(frozen=True)
class CareerFamilyClassifier:
    vectorizer: TfidfVectorizer
    label_encoder: LabelEncoder
    model: MLPClassifier
    model_version: str


def _load_artifact(path: Path, description: str):
    if not path.is_file():
        raise ModelLoadError(f"{description} not found at {path}")
    try:
        return joblib.load(path)
    except Exception as exc:
        raise ModelLoadError(f"{description} at {path} could not be loaded: {exc}") from exc


def load_classifier(model_dir: Path) -> CareerFamilyClassifier:
    model_dir = Path(model_dir)

    vectorizer = _load_artifact(model_dir / "tfidf_vectorizer.joblib", "TF-IDF vectorizer")
    label_encoder = _load_artifact(model_dir / "label_encoder.joblib", "label encoder")
    model = _load_artifact(model_dir / "mlp_model.joblib", "MLP model")

    if not isinstance(vectorizer, TfidfVectorizer):
        raise ModelLoadError("loaded vectorizer artifact is not a TfidfVectorizer")
    if not isinstance(label_encoder, LabelEncoder):
        raise ModelLoadError("loaded label-encoder artifact is not a LabelEncoder")
    if not isinstance(model, MLPClassifier):
        raise ModelLoadError("loaded model artifact is not an MLPClassifier")

    if set(label_encoder.classes_) != set(FAMILY_ORDER):
        raise ModelLoadError(
            f"label encoder classes {sorted(label_encoder.classes_)} do not match "
            f"expected career families {FAMILY_ORDER}"
        )

    model_path = model_dir / "mlp_model.joblib"
    model_version = hashlib.sha256(model_path.read_bytes()).hexdigest()

    return CareerFamilyClassifier(
        vectorizer=vectorizer,
        label_encoder=label_encoder,
        model=model,
        model_version=model_version,
    )


def predict_career_family(classifier: CareerFamilyClassifier, text: str) -> PredictionResponse:
    cleaned = global_leakage_removal(text)
    features = classifier.vectorizer.transform([cleaned])
    proba_row = classifier.model.predict_proba(features)[0]

    # model.classes_ holds the LabelEncoder's integer codes in whatever order
    # the model learned them (not assumed to be S/T/H/I/J/K/L order) - map
    # each back through the saved encoder to get the real family code.
    class_labels = classifier.label_encoder.inverse_transform(classifier.model.classes_)
    proba_by_family = {family: float(p) for family, p in zip(class_labels, proba_row)}

    if set(proba_by_family) != set(FAMILY_ORDER):
        raise RuntimeError(
            f"model classes {sorted(proba_by_family)} do not match expected "
            f"families {FAMILY_ORDER}"
        )

    predicted_family = max(proba_by_family, key=proba_by_family.get)

    probabilities = [
        FamilyProbability(
            family_code=family,
            family_name=FAMILY_NAMES[family],
            probability=proba_by_family[family],
        )
        for family in FAMILY_ORDER
    ]

    return PredictionResponse(
        family_code=predicted_family,
        family_name=FAMILY_NAMES[predicted_family],
        confidence=proba_by_family[predicted_family],
        probabilities=probabilities,
    )
