from fastapi import FastAPI

app = FastAPI(title="GradPath AI Service")


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}
