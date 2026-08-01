#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

echo "==> Frontend: lint, format, test, build"
(cd "$ROOT_DIR/frontend" && npm run lint && npm run format && npm run test && npm run build)

echo "==> Backend: mvnw verify"
(cd "$ROOT_DIR/backend" && ./mvnw -q verify)

echo "==> AI service: ruff, black, pytest"
AI_DIR="$ROOT_DIR/ai-service"
if [ -f "$AI_DIR/.venv/Scripts/python.exe" ]; then
  AI_PY="$AI_DIR/.venv/Scripts/python.exe"
elif [ -f "$AI_DIR/.venv/bin/python" ]; then
  AI_PY="$AI_DIR/.venv/bin/python"
else
  python -m venv "$AI_DIR/.venv"
  if [ -f "$AI_DIR/.venv/Scripts/python.exe" ]; then
    AI_PY="$AI_DIR/.venv/Scripts/python.exe"
  else
    AI_PY="$AI_DIR/.venv/bin/python"
  fi
  "$AI_PY" -m pip install --upgrade pip
  "$AI_PY" -m pip install -r "$AI_DIR/requirements.txt"
fi
(cd "$AI_DIR" && "$AI_PY" -m ruff check . && "$AI_PY" -m black --check . && "$AI_PY" -m pytest)

echo "==> Docker Compose: build and health checks"
COMPOSE=(docker compose -f "$ROOT_DIR/infra/docker-compose.yml")
"${COMPOSE[@]}" up -d --build

cleanup() {
  echo "==> Tearing down Docker Compose"
  "${COMPOSE[@]}" down
}
trap cleanup EXIT

check_health() {
  local name="$1" url="$2" retries=30
  echo "Waiting for $name at $url"
  for _ in $(seq 1 "$retries"); do
    if curl -fsS "$url" >/dev/null 2>&1; then
      echo "$name is healthy"
      return 0
    fi
    sleep 2
  done
  echo "ERROR: $name did not become healthy at $url"
  return 1
}

check_health "backend" "http://localhost:8081/actuator/health"
check_health "ai-service" "http://localhost:8000/health"
check_health "frontend" "http://localhost:5173"

echo "==> verify.sh completed successfully"
