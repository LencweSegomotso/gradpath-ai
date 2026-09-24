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
      of this commit. (The `RateLimiter` integration deferred here was
      completed in `5bba728`, dated 2026-09-24 below; the httpOnly
      refresh-token cookie/CSRF work and the password-reset flow remain
      outstanding.)
- **2026-09-23 — ML career-family classifier: dataset construction (Step
  1–7) and model training/selection (Step 8–9)** (separate track from M1,
  built for the AI/ML component of the project):
  - Built a leakage-controlled, deduplicated career-family classification
    dataset from the LinkedIn job-postings corpus (title-keyword weak
    labels across 7 consolidated technology career families — S/T/H/I/J/
    K/L), with cross-family duplicate-description conflicts excluded and
    same-family duplicates collapsed to one representative row (5,374
    total rows).
  - Split into a reproducible, stratified 70/15/15 train/validation/test
    set (seed 42, per-family shuffling, zero `description_hash`/
    `source_job_id` overlap between splits): **train 3,759 rows,
    validation 803 rows, test 812 rows**.
  - **Step 8** — trained four classifiers (XGBoost, RBF SVM, Random
    Forest, MLP) on a shared TF-IDF representation (fit on train only)
    and evaluated each on the validation split:
    - XGBoost: accuracy 0.8082, macro-F1 0.7636, weighted-F1 0.8056.
    - RBF SVM: accuracy 0.8070, macro-F1 0.7294, weighted-F1 0.7973.
    - Random Forest: accuracy 0.7933, macro-F1 0.7003, weighted-F1
      0.7781.
    - MLP: accuracy 0.8418, macro-F1 0.7924, weighted-F1 0.8387.
    - MLP selected as the winner by validation macro-F1 (0.7924).
  - **Step 9** — refit the TF-IDF vectorizer and a fresh MLP (identical
    hyperparameters, seed 42) on the combined train+validation set, then
    evaluated on the held-out test set exactly once:
    - accuracy 0.8695, macro precision 0.8655, macro recall 0.8187,
      macro-F1 0.8376, weighted-F1 0.8681.
    - Per-family test metrics (precision / recall / F1, support): S
      0.8875 / 0.9389 / 0.9125 (311); T 0.8720 / 0.8563 / 0.8640 (167);
      H 0.9074 / 0.7206 / 0.8033 (68); I 0.9254 / 0.8732 / 0.8986 (71);
      J 0.7614 / 0.8171 / 0.7882 (82); K 0.8636 / 0.6333 / 0.7308 (30);
      L 0.8409 / 0.8916 / 0.8655 (83).
    - K remains the weakest-performing family, consistent with its
      smaller support (30 test rows) relative to the other six families.
    - Confirmed: the test set was evaluated exactly once, and no model
      changes were made after that evaluation.
  - Production artifacts (fitted TF-IDF vectorizer, label encoder, final
    MLP model, metrics, confusion matrix, environment versions, full
    report) saved under `ai-service/models/career-family-classifier/`.
  - Committed and pushed to `origin/develop`: `dfce1b6` — `feat(ai): add
    trained career family classifier`.
- **2026-09-23 — FastAPI career-family prediction service** (loads the
  Step 9 production artifacts and exposes them over the internal AI-service
  API):
  - The production TF-IDF vectorizer, label encoder, and MLP model are
    loaded once during FastAPI `lifespan` startup (via a `create_app()`
    factory), not per request.
  - `POST /api/v1/career-family/predict` accepts validated text and
    returns the predicted family code, full family name, confidence, and
    probabilities for all seven families.
  - `GET /api/v1/career-family/health` reports classifier readiness and a
    model version (a content hash of the loaded model artifact) without
    exposing any filesystem path.
  - Inference text is passed through the exact same leakage-removal
    preprocessing (`app/nlp/text_cleaning.py`, ported verbatim from the
    dataset-construction pipeline) used to build the model's training
    text, so there is no train/inference skew.
  - The model artifact directory is configurable via
    `CAREER_FAMILY_MODEL_DIR`, defaulting to a path resolved relative to
    the AI-service source tree rather than the process's working
    directory.
  - Missing, corrupted, or incompatible model artifacts fail application
    startup clearly (`ModelLoadError`), verified by a test that triggers
    real FastAPI lifespan startup against a missing-artifact directory.
  - New runtime dependencies are pinned exactly to the versions that
    produced and validated the artifacts (`joblib`, `numpy`, `scipy`,
    `scikit-learn`, `threadpoolctl`); `xgboost` and `pandas` are excluded
    from the production AI-service, since only the MLP is served.
  - Verified: `ruff check` passed, `black --check` passed, and the full
    AI-service Pytest suite passed 12/12 (6 new API tests, 5 new
    model/cleaning tests, plus the pre-existing health test unaffected).
  - Verified in a real container build: `infra/docker/ai-service.Dockerfile`
    now also `COPY models models` (previously only copied `app/`, which
    caused the container to fail its health check since the model
    artifacts were unreachable at startup); after the fix, `/health`,
    `/api/v1/career-family/health`, and a live `/api/v1/career-family/predict`
    call all worked correctly inside the built container.
  - Committed and pushed to `origin/develop`: `61ed059` — `feat(ai):
    expose career family prediction endpoint`.
- **2026-09-24 — Spring Boot integration with the career-family
  prediction endpoint** (backend integration complete):
  - Added an authenticated `POST /api/v1/career-family/predict` on the
    Spring Boot backend (`CareerFamilyController`), protected by the
    existing M1 JWT security chain's default `anyRequest().authenticated()`
    rule — no new public route added.
  - `AnalysisService` is the sole backend component that calls the
    internal FastAPI AI service (per IMPLEMENTATION_PLAN.md Section 5),
    using a `RestClient` bean (`AiServiceClientConfig`) with a
    configurable base URL (`app.ai-service.base-url`, defaulting to
    `http://localhost:8000` locally and set to `http://ai-service:8000`
    in `infra/docker-compose.yml`) and explicit, positive-only connect
    and read timeouts.
  - Every FastAPI response is fully validated before being returned:
    family code must be one of S/T/H/I/J/K/L; family name must match its
    code; confidence and every probability must be present, finite, and
    within [0, 1]; all seven families must appear exactly once; the
    probabilities must sum to 1 within a documented `1e-6` tolerance; and
    confidence must match the predicted family's own listed probability
    within that same tolerance. Probabilities are matched back to family
    codes explicitly, never by assumed ordering.
  - AI-service timeouts, connection failures, and upstream 5xx map to a
    controlled `503`; unexpected upstream 4xx and any malformed/invalid
    response map to a controlled `502` — both via the shared `ApiError`
    envelope, with a safe, generic message only (no internal URLs, no
    stack traces, verified directly against a real 503 response with the
    AI service stopped).
  - Structured SLF4J logging on every successful prediction (family code,
    confidence, latency) — the submitted text itself is never logged.
  - No prediction data is persisted: the existing domain model
    (`MatchAnalysis`/`SkillGap`/etc.) has no entity for this capability,
    and IMPLEMENTATION_PLAN.md does not define where a career-family
    prediction would belong; persistence was deliberately left out of
    scope pending that decision, per explicit instruction.
  - Verified: the full backend Maven test suite passes **141/141** (0
    failures, 0 errors, 0 skipped) — 108 pre-existing M1 tests, 28 new
    `AnalysisService`/`CareerFamilyController` tests (success; blank/
    oversized input; connection failure; upstream 5xx; unexpected 4xx;
    malformed JSON; unknown family code; name/code mismatch; missing or
    duplicate family; non-summing or out-of-range probabilities;
    confidence mismatch; null list entries; empty response; missing
    numeric fields; non-finite values), and 5 new `AiServiceClientConfig`
    tests (rejecting zero/negative connect and read timeouts).
  - Verified: the full repository `scripts/verify.sh` passed end to end
    (frontend, backend, ai-service, Docker Compose build and all three
    health checks) with normal git hooks enabled, no `--no-verify`.
  - Investigated and worked around a local build-environment issue: on
    this machine, `docker-java`'s Windows named-pipe transport
    (`docker-java-transport-zerodep:3.7.1`, used by Testcontainers
    `2.0.5`) reproducibly hung indefinitely during the backend's
    Testcontainers-backed tests, confirmed via thread dumps blocked
    inside the named-pipe HTTP read — while the Docker CLI itself stayed
    fully responsive throughout on the same pipes. This is recorded as
    an **observed local issue with a validated temporary workaround**,
    not a proven upstream defect: scoping
    `DOCKER_HOST=tcp://localhost:2375` (Docker Desktop's existing
    localhost-only TCP listener, confirmed bound to `127.0.0.1`/`::1`
    only, never the network) to a single verification run reliably
    avoided the hang, while the Docker Desktop app restart, a full
    `wsl --shutdown` reset, and pointing the named-pipe client at the
    CLI's own active pipe did not. The TCP listener was re-disabled and
    `DOCKER_HOST` left unset afterward — no persistent environment or
    Docker Desktop settings changes remain from this investigation.
  - Committed and pushed to `origin/develop`: `4e073fd` — `feat(backend):
    integrate career family prediction service`.
- **2026-09-24 — Rate limiting for login and registration** (M1, Section
  7 and the "Apply rate limiting to login, registration, file upload and
  AI endpoints" authentication/security rule):
  - Wired the existing `RateLimiter`/`InMemoryRateLimiter` (a sliding
    window per key, `ConcurrentHashMap<String, AtomicReference<Window>>`
    with a CAS retry loop) into `AuthService.register()` and
    `AuthService.login()` as the first check in each method, before any
    input validation.
  - New `RateLimiterConfig` exposes an `authRateLimiter` bean reusing the
    app-wide `Clock` bean, configurable via
    `app.rate-limit.auth.max-attempts` / `AUTH_RATE_LIMIT_MAX_ATTEMPTS`
    (default 5) and `app.rate-limit.auth.window-minutes` /
    `AUTH_RATE_LIMIT_WINDOW_MINUTES` (default 15).
  - Attempts are keyed by `"register:" + ipAddress` and
    `"login:" + ipAddress` so the two endpoints never share attempt
    counts for the same client.
  - New `RateLimitExceededException` maps via `GlobalExceptionHandler` to
    `429 Too Many Requests` using the shared `ApiError` envelope with a
    fixed, generic message ("Too many requests. Please try again
    later.") — never the exception's own message — verified directly by
    a dedicated unit test.
  - Tests added across all required categories: allowed requests within
    the limit, requests blocked once the limit is exceeded, independent
    rate-limit keys per endpoint (exceeding one does not block the
    other), window expiry/reset using a real `InMemoryRateLimiter` and a
    controllable clock (blocked, then allowed again after the window
    elapses), and the safe `429` response body at both the
    `GlobalExceptionHandler` and `AuthController` levels (no internal
    exception detail leaked).
  - Verified: the full backend Maven test suite passes **151/151** (0
    failures, 0 errors, 0 skipped) — 141 pre-existing tests plus 10 new
    (7 in `AuthServiceTest`, 1 in `GlobalExceptionHandlerTest`, 2 in
    `AuthControllerTest`).
  - Verified: the full repository `scripts/verify.sh` passed end to end
    (frontend, backend, ai-service, Docker Compose build and all three
    health checks) with normal git hooks enabled, no `--no-verify`; the
    local Windows named-pipe Testcontainers issue described above did
    not recur during this commit, so the temporary
    `DOCKER_HOST=tcp://localhost:2375` workaround was not needed.
  - Committed and pushed to `origin/develop`: `5bba728` — `feat(auth):
    rate limit login and registration`.

## Not yet started

- Within M1: the password-reset flow is not yet implemented.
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

- Continue Milestone M1 — Authentication & RBAC: implement the
  password-reset flow, per `docs/architecture/IMPLEMENTATION_PLAN.md`
  Section 19.3.
