import pytest

from app.career_family.model import DEFAULT_MODEL_DIR, ModelLoadError, load_classifier
from app.nlp.text_cleaning import global_leakage_removal


def test_load_classifier_succeeds_with_real_artifacts():
    classifier = load_classifier(DEFAULT_MODEL_DIR)
    assert len(classifier.model_version) == 64


def test_load_classifier_raises_for_missing_directory(tmp_path):
    missing_dir = tmp_path / "does-not-exist"
    with pytest.raises(ModelLoadError):
        load_classifier(missing_dir)


def test_load_classifier_raises_for_corrupted_artifact(tmp_path):
    (tmp_path / "tfidf_vectorizer.joblib").write_bytes(b"not a real pickle")
    (tmp_path / "label_encoder.joblib").write_bytes(b"not a real pickle")
    (tmp_path / "mlp_model.joblib").write_bytes(b"not a real pickle")

    with pytest.raises(ModelLoadError):
        load_classifier(tmp_path)


def test_global_leakage_removal_lowercases_and_collapses_whitespace():
    cleaned = global_leakage_removal("  Hello   World  ")
    assert cleaned == "hello world"


def test_global_leakage_removal_strips_known_trigger_phrase():
    cleaned = global_leakage_removal("Experienced Software Engineer with Python skills")
    assert "software engineer" not in cleaned
