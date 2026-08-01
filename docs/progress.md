# GradPath AI Development Progress

## Current phase

M0 — Foundation (scaffolding only, no business logic) complete.

## Completed

- GitHub repository created.
- `main` and `develop` branches created.
- Safe Git hooks configured.
- Requirements, diagrams, and prototypes added.
- `CLAUDE.md` engineering instructions configured.
- Master implementation plan reviewed and saved to
  `docs/architecture/IMPLEMENTATION_PLAN.md`.
- **M0 — Foundation** (per `IMPLEMENTATION_PLAN.md` Section 20):
  - `frontend/`: Vite + React 19 + TypeScript 6 scaffold, Tailwind CSS 4
    configured with navy/indigo/purple design tokens, React Router with a
    placeholder route, ESLint 9-flat-config + Prettier, one passing Vitest
    test and one passing Playwright e2e spec.
  - `backend/`: Spring Boot 4.1.0 (Java 21) generated via Spring Initializr
    with an official Maven Wrapper, package skeleton per the approved
    layering (controller/dto/service/repository/entity/mapper/security/
    exception/config/audit), `GET /actuator/health` (public; all other
    routes require authentication), Flyway `V1__init.sql` creating the
    `users` table, one passing JUnit test against a real PostgreSQL 16.14
    instance via Testcontainers.
  - `ai-service/`: FastAPI scaffold (Python 3.13) with `GET /health`, ruff +
    black configured, one passing Pytest test, `LlmProvider` interface with
    a `MockProvider` stub.
  - `infra/`: `docker-compose.yml` bringing up postgres, backend,
    ai-service and frontend with healthchecks, a named Postgres volume, and
    a shared bridge network; a Dockerfile per service.
  - `.env.example` at the repository root and in each service.
  - `scripts/verify.sh`: lint + typecheck + test for all three services,
    plus a full Docker Compose build and health-check pass.
  - `.github/workflows/ci.yml`: mirrors `verify.sh` on push/PR to
    `develop`/`main`.
  - `docs/architecture/TECHNOLOGY_VERSIONS.md`: records the exact versions
    resolved and pinned for this milestone, and the reasoning behind
    deviations from the plan's initial proposals (Spring Boot 4.1 instead
    of 3.x, which is now EOL; TypeScript 6 instead of 7.0; React Router
    7.18.2 instead of v8).
  - Verified end to end: `scripts/verify.sh` exits 0, all four containers
    report healthy, and each service's health endpoint returns 200.

## Not yet started

- Authentication & RBAC and all subsequent milestones (M1 onward) per
  `IMPLEMENTATION_PLAN.md` Section 19.3. No registration, login, CV
  handling, matching, dashboards, chatbot, mentor or admin functionality
  exists yet — M0 is intentionally foundation-only.

## Next

- Begin Milestone M1 — Authentication & RBAC, as detailed in
  `docs/architecture/IMPLEMENTATION_PLAN.md` Section 19.3.
