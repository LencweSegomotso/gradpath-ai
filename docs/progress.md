# GradPath AI Development Progress

## Current phase

M1 — Authentication & RBAC (in progress).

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
- **M1 — Authentication & RBAC (in progress)** (per `IMPLEMENTATION_PLAN.md`
  Section 19.3 and Section 7):
  - JWT authentication and authorization layer implemented and wired into
    `SecurityConfig`: `JwtAuthenticationFilter` (validates the bearer access
    token via the existing `JwtService` and populates the security context
    with a typed `GradPathUserPrincipal`), `RestAuthenticationEntryPoint`
    (401) and `RestAccessDeniedHandler` (403) returning the shared
    `ApiError` JSON envelope (`timestamp`, `status`, `error`, `message`,
    `path`), and `CorsConfig` providing a baseline, environment-specific
    allowed-origins configuration (`app.cors.allowed-origins` /
    `CORS_ALLOWED_ORIGINS`, no wildcard).
  - `SecurityConfig` rewritten for M1: stateless JWT sessions, CORS wired
    in, `/actuator/health` and the provisional `/api/v1/auth/register`,
    `/api/v1/auth/login`, `/api/v1/auth/refresh` routes public, every other
    route (including the future `/api/v1/auth/logout` and
    `/api/v1/auth/me`) authenticated. These three public route strings are
    provisional M1 conventions, not yet backed by a real `AuthController`;
    they must be reconciled with its actual mappings once that controller
    is built.
  - Compatibility fixes required during implementation, confirmed against
    Spring Boot 4.1.0's actual dependency set rather than assumed from
    earlier Spring Boot versions:
    - `RestAuthenticationEntryPoint` and `RestAccessDeniedHandler` initially
      imported Jackson 2's `com.fasterxml.jackson.databind.ObjectMapper`,
      which does not exist on this project's classpath under Spring Boot
      4.1's Jackson 3 default; corrected to Jackson 3's
      `tools.jackson.databind.ObjectMapper`, with no `pom.xml` change
      needed (Jackson 3 is already provided transitively via
      `spring-boot-starter-webmvc`).
    - `SecurityConfigTest`'s `@WebMvcTest` import initially targeted the
      pre-Boot-4 package (`org.springframework.boot.test.autoconfigure.web.servlet`);
      corrected to Boot 4.1's relocated package
      (`org.springframework.boot.webmvc.test.autoconfigure`).
    - `SecurityConfigTest`'s nested test-only controller was not reliably
      registered by `@WebMvcTest(controllers = ...)`'s component-scan-based
      targeting alone under this Boot 4.1/Spring Security combination (a
      documented behaviour, not unique to this project); resolved by
      explicitly adding it to the test's `@Import({...})` list.
  - Verified: `SecurityConfigTest` passes 10/10 (public-route non-blocking,
    401/403 `ApiError` envelopes, valid/invalid token handling, CORS
    preflight allow/reject, `JwtAuthenticationFilter` presence in the
    assembled chain), and the full backend Maven test suite passes 88/88
    (0 failures, 0 errors, 0 skipped) — BUILD SUCCESS, with Docker Desktop
    running for the Testcontainers-backed repository/integration tests.
  - Not yet implemented (explicitly out of scope for this task): the
    planned httpOnly refresh-token cookie and its `SameSite`/`Secure`/
    `Path` attributes and CSRF strategy (Section 7) — recorded as a
    follow-up comment directly in `SecurityConfig.java`; password reset and
    `RateLimiter` wiring.
  - Committed, pushed, and verified green on `origin/develop`:
    - `1ff1788` — `fix(infra): supply local-development JWT secret to
      backend Docker Compose service`: prerequisite fix — `JwtService`
      requires `app.jwt.secret`/`APP_JWT_SECRET` with no default, which
      `infra/docker-compose.yml` did not previously supply to the backend
      container, causing its container health check to fail.
    - `1fa2510` — `feat(security): add JWT authentication infrastructure`:
      the JWT/security work described above.
    - `c6cbad8` — `fix(backend): add missing JWT prerequisites for CI`:
      `1fa2510` initially failed GitHub Actions on a clean checkout because
      `UserRole`, `JwtService`, `ClockConfig`, the JJWT dependencies in
      `pom.xml`, `JwtServiceTest`, and
      `backend/src/test/resources/application.yml` — all prerequisites from
      earlier, pre-#19 work — existed only in the local working copy and
      had not yet been committed.
  - Verified: GitHub Actions run
    [33097726422](https://github.com/LencweSegomotso/gradpath-ai/actions/runs/33097726422)
    passed all four jobs (`backend`, `frontend`, `ai-service`,
    `docker-health`) against a clean checkout of `c6cbad8` — this JWT/
    security slice of M1 is complete and green on `origin/develop`.
  - Task #20 — AuthController, authentication DTOs, and
    GlobalExceptionHandler — committed, pushed, and verified green on
    `origin/develop`:
    - `8b74109` — `feat(auth): add authentication API endpoints and error
      handling` (10 files):
      1. `backend/src/main/java/ai/gradpath/backend/controller/AuthController.java`
      2. `backend/src/main/java/ai/gradpath/backend/dto/AuthResponse.java`
      3. `backend/src/main/java/ai/gradpath/backend/dto/CurrentUserResponse.java`
      4. `backend/src/main/java/ai/gradpath/backend/dto/LoginRequest.java`
      5. `backend/src/main/java/ai/gradpath/backend/dto/RefreshRequest.java`
      6. `backend/src/main/java/ai/gradpath/backend/dto/RegisterRequest.java`
      7. `backend/src/main/java/ai/gradpath/backend/dto/RegisterResponse.java`
      8. `backend/src/main/java/ai/gradpath/backend/exception/GlobalExceptionHandler.java`
      9. `backend/src/test/java/ai/gradpath/backend/controller/AuthControllerTest.java`
      10. `backend/src/test/java/ai/gradpath/backend/exception/GlobalExceptionHandlerTest.java`
    - Endpoints implemented on `AuthController`:
      - `POST /api/v1/auth/register` — public, `201 Created`
      - `POST /api/v1/auth/login` — public, `200 OK`
      - `POST /api/v1/auth/refresh` — public at the `SecurityConfig` filter
        level, `200 OK`
      - `POST /api/v1/auth/logout` — authenticated, `204 No Content`
      - `GET /api/v1/auth/me` — authenticated, `200 OK`
    - `RegisterRequest`/`LoginRequest`/`RefreshRequest` validate input
      (`@NotBlank`, plus `@Size(min = 8, max = 64)` on the register
      password); `RegisterResponse`/`AuthResponse`/`CurrentUserResponse`
      mirror `AuthService`'s existing result records field-for-field.
    - `GlobalExceptionHandler` maps `DuplicateEmailException` (409),
      `InvalidCredentialsException` (401), `InvalidOrExpiredTokenException`
      (401), Bean Validation failures (400, deterministic field-sorted
      message), and malformed/unreadable JSON request bodies (400) to the
      shared `ApiError` envelope.
    - `AuthControllerTest` runs against the real M1 security chain
      (`SecurityConfig`, `CorsConfig`, `JwtService`,
      `RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`,
      `GlobalExceptionHandler`), mocking only `AuthService`; `/logout` and
      `/me` are exercised with real JWTs issued by the real `JwtService`,
      not a mocked `SecurityContext`.
    - `@MockitoBean`
      (`org.springframework.test.context.bean.override.mockito.MockitoBean`)
      was confirmed present via read-only inspection of this project's
      actually-resolved `spring-test:7.0.8` JAR before use, rather than
      assumed.
    - Verified: targeted Task #20 tests (`AuthControllerTest` +
      `GlobalExceptionHandlerTest`) pass 20/20; the full backend Maven test
      suite passes 108/108 (0 failures, 0 errors, 0 skipped); `./mvnw
      verify` reaches `BUILD SUCCESS`, including a successful `jar` and
      Spring Boot `repackage`; the repository's pre-commit hook passed its
      frontend, backend, AI-service, and Docker Compose checks; the
      automatic post-commit push succeeded, leaving `develop` and
      `origin/develop` synchronized (0 ahead, 0 behind).
    - Deferred / explicitly out of scope for this task: `RateLimiter`
      integration into the login/register endpoints; the planned httpOnly
      refresh-token cookie and its CSRF strategy (Section 7); the
      password-reset flow. `RateLimiter.java`, `InMemoryRateLimiter.java`,
      and `InMemoryRateLimiterTest.java` remain untracked and were not part
      of this commit.

## Not yet started

- Within M1: password-reset flow and `RateLimiter`/
  `InMemoryRateLimiter` wiring into the login/register endpoints are not
  yet implemented.
- The planned httpOnly refresh-token cookie (Section 7) — including its
  `SameSite`, `Secure`, and `Path` attributes, and the CSRF strategy for
  the refresh endpoint — has not been implemented. The current CSRF
  disablement in `SecurityConfig` is provisional and recorded as a
  follow-up in that file's comments; it must be revisited before this
  area is considered complete.
- M2 onward (per `IMPLEMENTATION_PLAN.md` Section 19.3): CV handling,
  matching, dashboards, chatbot, mentor and admin functionality — not
  started.

## Next

- Continue Milestone M1 — Authentication & RBAC: wire `RateLimiter`
  into the login/register endpoints and/or implement the password-reset
  flow, per `docs/architecture/IMPLEMENTATION_PLAN.md` Section 19.3.
