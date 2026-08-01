from app.llm.provider import LlmProvider


class MockProvider(LlmProvider):
    """Default provider for local development and automated tests."""

    def generate_explanation(self, context: dict) -> str:
        return "Mock explanation: results are provided without an external LLM call."

    def chat(self, message: str, context: dict) -> str:
        return "Mock assistant response."

    def generate_interview_questions(self, context: dict) -> list[str]:
        return ["Mock interview question."]
