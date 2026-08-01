from abc import ABC, abstractmethod


class LlmProvider(ABC):
    """Narrates already-computed results; never computes or alters a match score."""

    @abstractmethod
    def generate_explanation(self, context: dict) -> str: ...

    @abstractmethod
    def chat(self, message: str, context: dict) -> str: ...

    @abstractmethod
    def generate_interview_questions(self, context: dict) -> list[str]: ...
