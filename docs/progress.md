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
      completed in `5bba728`, and the password-reset flow was partially
      completed in `4d35b8e` — real email delivery still pending — both
      dated 2026-09-24 below; the httpOnly refresh-token cookie/CSRF work
      remains outstanding.)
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
- **2026-09-24 — Password-reset token flow (partially complete)** (M1,
  Section 7's `password_reset_token` design — hashed, time-limited,
  single-use, a successful reset revokes all existing refresh tokens):
  - `POST /api/v1/auth/password-reset` (public) and
    `POST /api/v1/auth/password-reset/confirm` (public) added to
    `AuthController`; both routes are on `SecurityConfig`'s `permitAll()`
    list alongside register/login/refresh.
  - New `PasswordResetToken` entity/`password_reset_token` table usage
    (the table itself already existed from `V3`): a 256-bit
    `SecureRandom` raw token is generated by `PasswordResetTokenService`,
    only its SHA-256 hash is ever persisted, with a configurable TTL
    (`app.jwt.password-reset-token-ttl-minutes` /
    `PASSWORD_RESET_TOKEN_TTL_MINUTES`, default 30). A token is rejected
    at the exact expiry instant, not only strictly after it.
  - `POST /api/v1/auth/password-reset` always returns the same fixed
    response body regardless of whether the email belongs to an existing
    or suspended account (no email sent, no audit record for those
    cases) — the response body never discloses account existence. This
    is explicitly **not** a timing-safe guarantee: the active-account
    path does strictly more work (token issuance, a mailer call, an
    audit write), so a precise timing measurement could still
    distinguish the two branches; no constant-time behavior is
    implemented or claimed.
  - **Atomicity and concurrent-reuse protection**: `AuthService
    .resetPassword` is `@Transactional` — the password update, token
    consumption, invalidation of the user's other outstanding reset
    tokens, and refresh-token revocation either all commit or none do.
    `PasswordResetToken` gained a new `version` column (Flyway `V4`,
    optimistic locking); `PasswordResetTokenService.markUsed` flushes its
    write immediately (`saveAndFlush`, not `save`), so a second
    concurrent consumption attempt on the same token fails fast with
    `ObjectOptimisticLockingFailureException` (mapped to the same safe
    `InvalidResetTokenException`) instead of silently succeeding twice.
  - A successful reset also invalidates every other outstanding
    (unused) reset token for that user
    (`PasswordResetTokenService.invalidateOutstandingTokens`), not just
    the one consumed.
  - `GlobalExceptionHandler.handleInvalidResetToken` returns a **fixed**
    safe message ("password reset token is invalid or expired"),
    hardcoded at the handler rather than forwarded from
    `ex.getMessage()` — mirrors the existing rate-limit-exceeded handler
    — so no future throw site of this exception can leak an unsafe
    message through this response, regardless of what message it was
    constructed with.
  - Rate limiting on both endpoints via the existing `RateLimiter` bean,
    keyed `"password-reset:"` / `"password-reset-confirm:"` (independent
    of login/register's own keys).
  - **No real email provider exists in this project** (confirmed by
    inspection before implementation — no SMTP settings, no
    `spring-boot-starter-mail`). Added a `PasswordResetMailer`
    interface, mirroring the existing `LlmProvider`/`MockProvider`
    abstraction pattern; its only implementation,
    `LoggingPasswordResetMailer`, only logs that an email would have
    been sent (never the token or recipient) and is gated to
    `@Profile({"dev", "test"})` as an **explicit allow-list**, not a
    `"!prod"` deny-list. `application.yml` (shared by every environment)
    intentionally sets no default active profile, so an environment that
    forgets to activate one gets no `PasswordResetMailer` bean and fails
    application startup, rather than silently shipping a deployment that
    never actually delivers reset emails. `dev` is activated explicitly
    where needed: `backend/pom.xml`'s `spring-boot-maven-plugin`
    configuration for local `./mvnw spring-boot:run` launches, and
    `infra/docker-compose.yml`'s `SPRING_PROFILES_ACTIVE` for the
    development Compose environment; `test` is activated by
    `backend/src/test/resources/application.yml` for the backend test
    suite.
  - Verified: the full backend Maven test suite passes **192/192** (0
    failures, 0 errors, 0 skipped) — 151 pre-existing tests plus 41 new,
    including:
    - A real-Postgres repository test proving the optimistic-locking
      guard: two independently-loaded copies of the same token row, the
      second writer's stale update fails with
      `ObjectOptimisticLockingFailureException`.
    - `AuthServiceResetPasswordRollbackTest`: a real Spring context
      against a real Postgres container with the **real**
      `RefreshTokenService` (not mocked) — it genuinely issues and then
      genuinely revokes a refresh token — with only `AuditService`
      mocked to fail on the method's very last call, strictly after
      revocation has already run for real. Re-reading all affected rows
      through fresh repository calls made after `resetPassword` has
      fully returned (its transaction already committed or rolled back)
      confirms the password hash, the consumed token's `usedAt`, the
      other outstanding token's `usedAt`, and the refresh token's
      `revokedAt` all retained their original database state — proving
      the whole transaction rolled back together, not just that one
      downstream call was skipped.
    - A profile-gating test proving `LoggingPasswordResetMailer`
      registers under `dev`/`test` and is absent under any other
      profile.
  - Verified: the full repository `scripts/verify.sh` passed end to end
    (frontend, backend, ai-service, Docker Compose build and all three
    health checks), including the Docker Compose backend container
    itself starting healthy with `SPRING_PROFILES_ACTIVE: dev` set —
    live confirmation that the mailer bean resolves correctly with no
    shared default profile to fall back on.
  - **Known limitations — this feature is partially complete**:
    - **Real email delivery is not implemented.** Only the dev/test-only
      logging mailer exists; a real SMTP/SES `PasswordResetMailer`
      implementation must be added, registered under a future `prod`
      profile, before this feature can be considered production-ready.
    - **Refresh-token revocation does not invalidate access JWTs already
      issued before the reset.** Access tokens are short-lived and
      stateless; one issued moments before a reset remains valid until
      it naturally expires (`app.jwt.access-token-ttl-seconds`, 15
      minutes by default).
  - Committed and pushed to `origin/develop`: `4d35b8e` — `feat(auth):
    add password reset token flow`.
- **2026-09-25 — SMTP password-reset mailer (provider implementation
  complete; production configuration and real delivery validation
  pending)**: adds a real, configurable `SmtpPasswordResetMailer` behind
  the existing `PasswordResetMailer` interface, mirroring the
  AI-provider abstraction pattern already used elsewhere in this
  codebase.
  - **Exclusive mailer selection**: `LoggingPasswordResetMailer`'s
    `@Profile` changed from `{"dev", "test"}` to
    `{"dev & !smtp", "test & !smtp"}`; `SmtpPasswordResetMailer` stays
    `@Profile("smtp")` unconditionally. This makes "smtp" always win
    when active alongside "dev"/"test" — without the `& !smtp`
    carve-out, activating e.g. `dev,smtp` together would register both
    mailer beans and fail `AuthService`'s single-`PasswordResetMailer`
    constructor injection with `NoUniqueBeanDefinitionException`.
    Verified by a new `PasswordResetMailerProfileExclusivityTest` (6
    scenarios): `dev+smtp`, `test+smtp`, and `dev+test+smtp` each
    resolve to exactly `SmtpPasswordResetMailer`; `dev+test` alone
    resolves to exactly `LoggingPasswordResetMailer`; no relevant
    profile active still registers no mailer at all (fails application
    startup, unchanged from before).
  - **TLS required by default, not merely enabled**: `SmtpMailerConfig`
    sets `mail.smtp.starttls.required` and
    `mail.smtp.ssl.checkserveridentity` alongside `starttls.enable`,
    all tied to one `app.mail.smtp.tls-required` flag (`SMTP_TLS_REQUIRED`,
    default `true`). Plain `starttls.enable` alone is opportunistic —
    JavaMail silently falls back to a plaintext connection (leaking
    credentials) if the server doesn't offer STARTTLS; `required` makes
    the send fail outright instead. Verified directly against the real
    `JavaMailSenderImpl` properties produced by the bean.
  - **Reset URL validated, tokens correctly encoded**:
    `SmtpPasswordResetMailer`'s constructor parses
    `app.frontend.password-reset-url` as a `URI` and rejects non-http(s)
    schemes or a missing host at startup, before any email is ever
    built. The raw token is `URLEncoder`-encoded (UTF-8) into the reset
    link. The link is built entirely from this configured, trusted URL
    — the class has no access to an `HttpServletRequest` at all, so a
    client-supplied `Host` header can never influence it.
  - **Safe failure logging**: delivery failures are caught inside
    `sendPasswordResetEmail` and logged with only the exception's class
    name — never `e.getMessage()`, the raw token, the constructed link,
    or SMTP credentials — and never rethrown, so `AuthService.requestPasswordReset`
    still returns its one fixed response regardless of whether delivery
    itself failed — the caller cannot tell "no such account" from
    "account exists but delivery failed" by response shape or
    exception. This is a response-shape guarantee only: as already
    noted above, the active-account path does strictly more work, so a
    precise timing measurement could still distinguish the branches;
    no timing-safe behavior is implemented or claimed here either.
    Verified with a Logback `ListAppender` attached to the mailer's
    logger, asserting captured log lines never contain the SMTP
    password, username, raw token, or reset link, and never attach a
    stack trace.
  - **Local SMTP delivery tests**: `SmtpPasswordResetMailerTest` runs
    against GreenMail, a real, local, in-JVM SMTP server — no real mail
    provider is contacted. Covers successful delivery (recipient,
    sender, subject, body containing the correctly-encoded reset link),
    a base URL that already has a query string (token appended with
    `&`), authentication failure, and an unreachable server — all
    without throwing.
  - **No external email was sent** by any test or verification run in
    this change: every `SmtpPasswordResetMailer` invocation during
    testing targeted GreenMail on `localhost`; no environment's current
    configuration activates the "smtp" profile, so no environment sends
    real email as a result of this commit.
  - Verified: the full backend Maven test suite passes **230/230** (0
    failures, 0 errors, 0 skipped) — 192 pre-existing tests plus 38 new
    (`SmtpMailerConfigTest`, `SmtpPasswordResetMailerTest`,
    `SmtpPasswordResetMailerProfileTest`,
    `PasswordResetMailerProfileExclusivityTest`, and an updated
    `LoggingPasswordResetMailerProfileTest`).
  - Verified: the full repository `scripts/verify.sh` passed end to end
    (frontend, backend, ai-service, Docker Compose build and all three
    health checks) — confirmed with a properly captured exit code
    (output redirected directly to a file, not piped through `tail`,
    so the reported status is `verify.sh`'s own exit code): `0`.
  - **Known limitations — the SMTP provider implementation is complete,
    but it is not yet production-ready**:
    - **No real SMTP credentials or provider have been configured or
      exercised.** `app.mail.smtp.host`/`username`/`password` have no
      defaults and are only read under the explicit "smtp" profile,
      which no environment currently activates. Real-provider delivery
      (e.g. against actual SES/SMTP-relay credentials) has not been
      validated — only GreenMail, a local test server, has.
    - **Refresh-token revocation does not invalidate access JWTs
      already issued before a reset.** Access tokens are short-lived
      and stateless; one issued moments before a reset remains valid
      until it naturally expires (`app.jwt.access-token-ttl-seconds`,
      15 minutes by default) — unchanged from the prior entry.
    - The planned httpOnly refresh-token cookie and its CSRF strategy
      (Section 7) remain unimplemented — unchanged from the prior
      entry; see "Not yet started" below.
  - Committed and pushed to `origin/develop`: `3bb271b` — `feat(auth):
    add SMTP password reset mailer`.

## Not yet started

- Within M1: the SMTP password-reset provider is implemented and tested
  against a local SMTP server, but is not activated in any environment
  and has not been validated against a real SMTP/SES provider — real
  production credentials, a chosen provider, and a `prod`-profile
  activation strategy are still needed (see the SMTP mailer entry
  above).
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

- Continue Milestone M1 — Authentication & RBAC: select a real SMTP/SES
  provider and production credentials, activate the existing "smtp"
  profile for that environment, and validate real-provider delivery
  end to end (the `SmtpPasswordResetMailer` implementation itself is
  already complete and tested against a local SMTP server), per
  `docs/architecture/IMPLEMENTATION_PLAN.md` Section 19.3.
