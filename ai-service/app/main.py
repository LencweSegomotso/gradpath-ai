import os
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI

from app.api.career_family import router as career_family_router
from app.career_family.model import DEFAULT_MODEL_DIR, load_classifier


def _resolve_model_dir() -> Path:
    override = os.getenv("CAREER_FAMILY_MODEL_DIR")
    return Path(override) if override else DEFAULT_MODEL_DIR


def create_app(model_dir: Path | None = None) -> FastAPI:
    resolved_dir = model_dir if model_dir is not None else _resolve_model_dir()

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        app.state.career_family_classifier = load_classifier(resolved_dir)
        yield

    application = FastAPI(title="GradPath AI Service", lifespan=lifespan)

    @application.get("/health")
    def health() -> dict[str, str]:
        return {"status": "ok"}

    application.include_router(career_family_router)
    return application


app = create_app()
