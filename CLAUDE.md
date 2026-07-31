# GradPath AI Engineering Instructions

## Project purpose

GradPath AI is an AI-assisted graduate employability, career-readiness,
skills-gap analysis and career-guidance platform.

The system has three main user roles:

1. Student / Graduate
2. Mentor / Career Adviser
3. Administrator

The platform must help graduates:

- create and maintain career profiles;
- upload and manage CVs;
- track job applications;
- compare CVs with job descriptions;
- view transparent job-match scores;
- identify missing skills;
- receive personalised learning recommendations;
- prepare for interviews;
- communicate with an AI career assistant;
- receive mentor feedback;
- monitor career-readiness progress.

## Sources of truth

Before planning or implementing any feature, read the relevant files under:

- `docs/requirements/`
- `docs/diagrams/`
- `docs/prototypes/`
- `docs/architecture/`
- `docs/api/`
- `docs/decisions/`
- `docs/progress.md`

The approved Assignment 1 document defines the business requirements.

The corrected diagrams define the intended system relationships and architecture.

The prototype images define the intended visual direction and page structure.

Sample names, dates, companies, statistics and profile pictures shown in the
prototypes are demonstration data only. Do not hard-code them as production
application data.

## Approved technology direction

### Frontend

- React
- TypeScript
- Vite
- Tailwind CSS
- React Router
- TanStack Query
- React Hook Form
- Zod
- Vitest
- React Testing Library
- Playwright

### Backend

- Java 21
- Spring Boot
- Maven Wrapper
- Spring Web
- Spring Security
- Spring Data JPA
- Bean Validation
- PostgreSQL
- Flyway
- OpenAPI / Swagger
- JUnit
- Mockito
- Testcontainers

### AI service

- Python
- FastAPI
- Pydantic
- Pytest
- Natural-language processing
- Deterministic weighted matching
- Recommendation engine
- Configurable LLM provider

### Infrastructure

- Docker
- Docker Compose
- GitHub Actions
- AWS EC2, RDS and S3 as the first production target
- Azure VM, Azure Database for PostgreSQL and Blob Storage compatibility
- Nginx
- HTTPS
- Environment-based configuration

## Repository structure

Use this intended structure:

- `frontend/` – React TypeScript application
- `backend/` – Spring Boot application
- `ai-service/` – Python FastAPI application
- `docs/` – requirements, diagrams, prototypes and technical documentation
- `infra/` – Docker, AWS, Azure and Nginx configuration
- `scripts/` – setup, verification and operational scripts
- `.github/workflows/` – continuous integration and deployment workflows

Do not create separate Git repositories inside these folders.

## Architecture rules

1. The React frontend communicates with the Spring Boot REST API.
2. The frontend must not connect directly to PostgreSQL.
3. The frontend must not contain database passwords or private API keys.
4. Spring Boot owns business logic, authentication, authorisation and persistence.
5. Spring Boot communicates with the FastAPI AI service through an internal API.
6. The AI service must not write directly to PostgreSQL.
7. Spring Boot saves AI results after validating them.
8. Uploaded CV files must use a storage abstraction.
9. Local development may use mounted Docker storage.
10. Production must support private S3 or Azure Blob Storage.
11. PostgreSQL schema changes must use Flyway migrations.
12. Do not depend on Hibernate automatic schema updates in production.
13. REST controllers must use DTOs and must not expose JPA entities directly.
14. All APIs must return consistent success and error responses.
15. All important operations must support logging and audit information.

## AI rules

GradPath AI uses a hybrid AI architecture:

1. NLP extracts information from CVs and job descriptions.
2. A deterministic weighted algorithm calculates job-match scores.
3. A recommendation engine identifies skills and learning activities.
4. A generative AI assistant explains results and provides career guidance.

The numeric match score must be calculated by application code.

The LLM must not invent the match percentage.

The system must continue to provide deterministic matching results when the
external LLM provider is unavailable.

Create an AI-provider abstraction so that the project can support:

- Anthropic;
- Amazon Bedrock;
- Azure OpenAI;
- another approved provider;
- a local or mock provider for development and automated tests.

Never place an AI API key in frontend code.

## User roles and permissions

### Student / Graduate

A student may:

- manage their own profile;
- manage their own CVs;
- manage their own applications;
- analyse their CV against job descriptions;
- view their own skills gaps;
- use the AI career assistant;
- follow learning paths;
- prepare for interviews;
- view feedback intended for them.

A student must not access another student's private information.

### Mentor / Career Adviser

A mentor may:

- view students assigned to them;
- review authorised CV and match results;
- provide feedback;
- recommend skills and resources;
- monitor learning progress;
- record session notes;
- view approved mentee reports.

A mentor must not manage system users or permissions.

Private mentor notes must not be displayed to students.

### Administrator

An administrator may:

- manage users;
- assign roles and permissions;
- activate or suspend accounts;
- manage system data and catalogues;
- view platform analytics;
- review audit logs;
- manage system settings and integrations.

Backend security must enforce every permission. Hiding a button in the
frontend is not sufficient security.

## Authentication and security rules

1. Hash passwords with an approved secure password-hashing algorithm.
2. Never store plain-text passwords.
3. Use short-lived access tokens.
4. Use secure refresh-token handling and rotation.
5. Revoke refresh tokens during logout or suspicious activity.
6. Validate input in the frontend and backend.
7. Restrict uploaded file types and sizes.
8. Rename uploaded files safely.
9. Scan or validate files before processing where practical.
10. Prevent path traversal.
11. Apply rate limiting to login, registration, file upload and AI endpoints.
12. Configure CORS using environment-specific allowed origins.
13. Do not use wildcard production CORS rules.
14. Do not expose PostgreSQL publicly.
15. Never commit secrets, credentials, private keys or production configuration.
16. Store production secrets in an approved cloud secret-management service.
17. Do not log passwords, tokens, CV contents or sensitive personal information.
18. Apply the principle of least privilege.
19. Consider POPIA requirements in data collection, access and retention.
20. Provide clear errors without exposing internal stack traces to users.

## Coding rules

1. Inspect the existing project before making changes.
2. Work only on the feature requested in the current task.
3. Do not rewrite unrelated code.
4. Do not copy TrackMyCareer tutorial code, wording, database structure or UI.
5. Do not claim work is complete when placeholder functionality remains.
6. Do not leave compilation errors.
7. Do not disable tests to make verification pass.
8. Do not delete a failing test unless the requirement has genuinely changed.
9. Use clear and descriptive names.
10. Keep methods and components focused.
11. Avoid duplicated business logic.
12. Use strict TypeScript.
13. Avoid TypeScript `any` unless there is a documented reason.
14. Add comments only when they clarify non-obvious reasoning.
15. Use accessible semantic HTML.
16. Support keyboard navigation.
17. Include loading, empty, success and error states.
18. Make interfaces responsive.
19. Follow the approved navy, indigo and purple GradPath AI design direction.
20. Use reusable design-system components instead of repeating page styles.

## Backend layering

Prefer this general structure:

- controller
- dto
- service
- repository
- entity
- mapper
- security
- exception
- configuration

Controllers handle HTTP concerns.

Services contain business logic.

Repositories handle persistence.

Entities represent database persistence.

DTOs represent API requests and responses.

Mappers convert between entities and DTOs.

## Database rules

1. Use PostgreSQL.
2. Use Flyway migration files.
3. Do not edit an already-applied production migration.
4. Create a new migration for later schema changes.
5. Add indexes for important lookups.
6. Use foreign-key constraints.
7. Use unique constraints where required.
8. Use audit timestamps where appropriate.
9. Use database transactions for multi-step operations.
10. Do not store uploaded CV binary content directly in ordinary database columns.
11. Do not use production data in tests.
12. Use Testcontainers for database integration tests.

## API rules

1. Use versioned routes such as `/api/v1/...`.
2. Use appropriate HTTP methods.
3. Use appropriate HTTP status codes.
4. Validate request DTOs.
5. Use consistent pagination for list endpoints.
6. Use consistent filtering and sorting conventions.
7. Return consistent error objects.
8. Document endpoints using OpenAPI.
9. Do not expose internal exception messages.
10. Add authorisation tests for protected endpoints.

## Testing requirements

Every feature must include appropriate automated tests.

Use:

- frontend unit and component tests;
- backend unit tests;
- backend integration tests;
- repository tests;
- role and permission tests;
- AI-service tests;
- Playwright end-to-end tests for important workflows;
- Docker and health-check verification.

Important workflows include:

- registration;
- login and logout;
- token refresh;
- profile management;
- CV upload;
- application tracking;
- CV and job analysis;
- AI career guidance;
- mentor feedback;
- administrator user management.

## Git rules

The normal development branch is `develop`.

Do not commit directly to `main`.

Do not push directly to `main`.

Use feature branches when a task is large or risky.

Never use:

- `git push --force`;
- destructive resets without explicit approval;
- commands that discard unrelated user work;
- commands that rewrite published history.

Use Conventional Commit messages, for example:

- `feat: add student registration`
- `fix: correct refresh token validation`
- `test: add job matching integration tests`
- `docs: update API documentation`
- `chore: configure Docker Compose`

## Required end-of-task process

At the end of every implementation task:

1. Review all changed files.
2. Run `git status`.
3. Run `git diff`.
4. Run `./scripts/verify.sh` when it exists.
5. Fix all failures caused by the task.
6. Confirm no secrets or generated private files will be committed.
7. Update `docs/progress.md`.
8. Stage only relevant changes.
9. Create a Conventional Commit.
10. Push the current approved branch to GitHub.
11. Report:
    - what was implemented;
    - files changed;
    - tests executed;
    - verification result;
    - commit hash;
    - branch pushed;
    - any known limitations.

If verification fails and cannot be corrected, do not commit or push the
unfinished implementation. Report the exact failure.

## Task-control rule

Do not attempt to build the entire GradPath AI platform in a single task.

Implement one approved milestone at a time.

Do not begin a later milestone before the current milestone satisfies its
acceptance criteria.

When requirements are ambiguous, stop and explain the ambiguity instead of
inventing important business rules.
