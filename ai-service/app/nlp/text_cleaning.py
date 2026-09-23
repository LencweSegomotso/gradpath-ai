"""Text-cleaning transformation used to build the career-family classifier's
training text (``cleaned_description``). Ported verbatim from the dataset
construction pipeline so inference-time text goes through the identical
transformation the model was trained on; do not modify this vocabulary or
logic without retraining the model.
"""

import re

java_re = re.compile(r"(?<![A-Za-z0-9_])java(?![A-Za-z0-9_])")

sre_re = re.compile(r"(?<![A-Za-z0-9_])sre(?![A-Za-z0-9_])")

groups = {
    "A": [
        "software engineer",
        "software developer",
        "application developer",
        "applications developer",
        "programmer",
        "programmer analyst",
    ],
    "C": [
        "web developer",
        "frontend",
        "front-end",
        "front end",
        "backend",
        "back-end",
        "back end",
        "full stack",
        "full-stack",
        "fullstack",
    ],
    "D": [
        "mobile developer",
        "mobile app",
        "android",
        "ios developer",
        "ios engineer",
    ],
    "E": [
        "data analyst",
        "business intelligence",
        "bi developer",
        "bi analyst",
        "analytics",
    ],
    "F": [
        "data engineer",
        "etl developer",
        "etl engineer",
        "data warehouse",
        "data warehousing",
    ],
    "G": [
        "data scientist",
        "machine learning",
        "ml engineer",
        "artificial intelligence",
        "ai engineer",
    ],
    "H": [
        "devops",
        "cloud engineer",
        "cloud architect",
        "platform engineer",
        "site reliability",
    ],
    "I": [
        "cybersecurity",
        "cyber security",
        "security analyst",
        "security engineer",
        "information security",
        "soc analyst",
        "penetration tester",
        "penetration testing",
    ],
    "J": [
        "network engineer",
        "network administrator",
        "systems administrator",
        "system administrator",
        "sysadmin",
        "infrastructure engineer",
    ],
    "K": [
        "quality assurance",
        "qa engineer",
        "qa analyst",
        "test engineer",
        "test automation",
        "automation tester",
        "software tester",
    ],
    "L": [
        "business analyst",
        "systems analyst",
        "system analyst",
        "technical analyst",
    ],
}


def build_global_vocab_sorted() -> list[str]:
    raw_phrases = []
    for keywords in groups.values():
        raw_phrases.extend(keywords)

    assert len(raw_phrases) == 66, "expected 66 raw phrases"

    distinct_phrases = set(raw_phrases)
    assert len(distinct_phrases) == 66, "expected 66 distinct phrases"

    assert "java" not in distinct_phrases, "java must be regex-only"
    assert "sre" not in distinct_phrases, "sre must be regex-only"

    vocab_sorted = sorted(distinct_phrases, key=lambda p: (-len(p), p))
    return vocab_sorted


GLOBAL_VOCAB_SORTED = build_global_vocab_sorted()


def global_leakage_removal(description_text: str) -> str:
    cleaned = " ".join(description_text.split()).casefold()

    while True:
        before = cleaned
        for phrase in GLOBAL_VOCAB_SORTED:
            cleaned = cleaned.replace(phrase, " ")
        cleaned = java_re.sub(" ", cleaned)
        cleaned = sre_re.sub(" ", cleaned)
        cleaned = " ".join(cleaned.split())
        if cleaned == before:
            break

    return cleaned
