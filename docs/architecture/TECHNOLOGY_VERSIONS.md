# Technology Versions — M0 Foundation

Recorded per `IMPLEMENTATION_PLAN.md` Section 17. Versions below are what was
actually resolved and pinned when M0 was built (2026-08-01), verified against
each project's official release channel at that time. Re-verify against
official sources before bumping any of these in a later milestone.

## Frontend (`frontend/`)

| Dependency | Version | Notes |
|---|---|---|
| Node.js | 22.15.0 (installed) | Node 22 is Maintenance LTS; Node 24 is current Active LTS |
| React | 19.2.8 | |
| TypeScript | 6.0.2 | **Not** 7.0 — TypeScript 7.0 (GA July 2026) has no stable programmatic API yet, so `typescript-eslint` and Vite's type-checking tooling cannot run on it. Revisit once TS 7.1 ships. |
| Vite | 8.2.0 | |
| Tailwind CSS | 4.3.3 | CSS-first config via `@theme` in `src/index.css`, not `tailwind.config.js` |
| React Router (`react-router-dom`) | 7.18.2 | **Not** v8 — v8 requires Node ≥22.22.0; this machine has 22.15.0. Also not 7.11.0–7.17.x, which carry a batch of high-severity CVEs (XSS, RCE, DoS) patched in 7.18.2. |
| ESLint | 10.8.0 | Flat config (`eslint.config.js`); replaces the `oxlint` default now shipped by `create-vite` to honour CLAUDE.md's approved ESLint + Prettier stack |
| Prettier | 3.9.6 | |
| Vitest | 4.1.10 | |
| Playwright (`@playwright/test`) | 1.62.1 | |

**Known accepted `npm audit` finding**: `react-router` 7.18.2 is flagged for
`GHSA-qwww-vcr4-c8h2` (RSC Mode CSRF Bypass), fixed only in 8.3.0. This
project is a client-only Vite SPA that never enables React Router's RSC/server
actions, so the vulnerable code path is not reachable. Accepted for M0;
re-evaluate when the Node version is upgraded enough to move to v8.

## Backend (`backend/`)

| Dependency | Version | Notes |
|---|---|---|
| Java | 21 (21.0.11 installed) | LTS, per CLAUDE.md |
| Spring Boot | 4.1.0 | Spring Boot 3.x reached end-of-life 2026-06-30 (final patch 3.5.16); 4.1.0 is the current supported release. Built on Spring Framework 7 — some 3.x-era APIs differ; account for this in M1+. |
| Maven Wrapper | 3.3.4 (wrapper script), bootstraps Apache Maven 3.9.16 | Generated via Spring Initializr (`start.spring.io`), the official reproducible method — no global Maven was installed |
| PostgreSQL (runtime + Testcontainers) | 16.14 (`postgres:16.14-alpine`) | |
| Flyway | managed by the Spring Boot 4.1.0 parent BOM (`flyway-database-postgresql`) | |
| Testcontainers | 2.0.5 | Major version renamed Maven artifacts (`testcontainers-postgresql`, `testcontainers-junit-jupiter` instead of `postgresql`/`junit-jupiter`) |

**Note on `bootVersion`**: Spring Initializr's metadata lists the release as
`4.1.0.RELEASE`, but the actual Maven Central coordinate is `4.1.0` (no
`.RELEASE` suffix) — using the metadata id verbatim fails dependency
resolution. `pom.xml` uses `4.1.0`.

## AI service (`ai-service/`)

| Dependency | Version | Notes |
|---|---|---|
| Python | 3.13.3 | Used consistently for the local `.venv` and the Docker image (`python:3.13-slim`); confirmed compatible with FastAPI/Pydantic/pytest/ruff/black with no fallback needed |
| FastAPI | 0.141.1 | |
| Pydantic | 2.13.4 | |
| Pytest | 9.1.1 | |
| Ruff | 0.16.1 | |
| Black | 26.5.1 | |
| httpx | 0.28.1 | Starlette's `TestClient` currently emits a deprecation notice recommending `httpx2`; not yet acted on for M0 since tests pass and `httpx2` is very new — revisit in a later milestone. |

Exact pinned versions for all transitive dependencies are in
`ai-service/requirements.txt` (generated via `pip freeze`).

## Infrastructure

| Component | Version |
|---|---|
| PostgreSQL (Docker) | `postgres:16.14-alpine` |
| Backend runtime image | `eclipse-temurin:21-jre-alpine` (build stage: `eclipse-temurin:21-jdk-alpine`) |
| AI-service image | `python:3.13-slim` |
| Frontend dev image | `node:22-alpine` |
| Docker | 27.2.0 |
| Docker Compose | v2.29.2 |

## Local port remapping

Ports 8080 and 5432 were already bound on the development machine by a local
Oracle TNS Listener and a native PostgreSQL service respectively. Container
ports are unchanged; only the host-side mapping in
`infra/docker-compose.yml` was remapped:

| Service | Container port | Host port |
|---|---|---|
| postgres | 5432 | 5433 |
| backend | 8080 | 8081 |
| ai-service | 8000 | 8000 |
| frontend | 5173 | 5173 |

`backend/.env.example` reflects the host-side port (5433) for developers
running Spring Boot directly on the host against `docker compose up -d
postgres`. Inside the Compose network, services still address each other on
the standard container ports (e.g. `backend` connects to `postgres:5432`).
