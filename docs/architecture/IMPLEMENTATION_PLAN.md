# GradPath AI — Master Implementation Plan

**Status**: Approved. This document is the saved, complete record of the
revised GradPath AI implementation plan produced during the prior planning
session. It is documentation only — no application code has been created
from it yet.

**Classification legend used throughout:**

- `VERIFIED REQUIREMENT` — stated explicitly in the Assignment 1 document, a
  diagram, or a prototype.
- `APPROVED DECISION` — resolved by explicit project-owner instructions
  (the original scoping answers, plus the corrections captured in this
  revision).
- `TECHNICAL PROPOSAL` — an architectural recommendation not written in any
  source document; approved as a *starting* configuration but not itself a
  requirement.
- `FUTURE ENHANCEMENT` — deliberately out of scope for the assessed MVP; may
  continue after the academic deadline.
- `UNRESOLVED DECISION` — still needs a decision from the project owner
  (see Section 23).

A full recap of every item under each of these five categories is in
**Section 22 — Classification Summary**.

---

## Context

GradPath AI is a Tshwane University of Technology final-year project
(ISJ107V, student 222766745). The approved Assignment 1 project period is
**3 February 2026 to 3 October 2026** `VERIFIED REQUIREMENT` (per project-owner
correction) — this date range is part of the approved submission and is not
altered by this plan.

As of the writing of this plan (31 July 2026), no application code existed in
this repository — only requirements, diagrams, prototypes and engineering
instructions had been committed. This plan does **not** claim that any
development milestone was completed between February and July 2026. It
starts from the actual state at the time (nothing built) and lays out a
realistic sequence for the remaining time to 3 October 2026, prioritised so
the features required for the assessed MVP land first (Section 19).

---

## 1. Project Understanding

**Business problem** `VERIFIED REQUIREMENT`: South African graduates struggle
to move from qualification to employment — not purely a jobs-availability
problem, but a fragmentation problem. CVs, vacancy search, learning,
reminders and adviser contact live in disconnected systems, so graduates
don't know which skills they're missing for a given role, and advisers can't
scale personal attention across many students.

**Goal** `VERIFIED REQUIREMENT`: Deliver a secure prototype by 3 October 2026
letting computing students/graduates analyse CV-to-job compatibility, see a
transparent weighted match score, identify skills gaps, get AI-supported
career guidance, and track applications — with mentor oversight and admin
governance.

**Three roles** `VERIFIED REQUIREMENT`: Student/Graduate, Mentor/Career
Adviser, Administrator (no recruiter role in v1 — explicitly excluded).

### Student / Graduate
May manage their own profile, CVs and applications; analyse their CV
against job descriptions; view their own skills gaps; use the AI career
assistant; follow learning paths; prepare for interviews; view feedback
intended for them. A student must not access another student's private
information.

### Mentor / Career Adviser
May view students assigned to them; review authorised CV and match results;
provide feedback; recommend skills and resources; monitor learning progress;
record session notes; view approved mentee reports. A mentor must not manage
system users or permissions. Private mentor notes must not be displayed to
students.

### Administrator
May manage users; assign roles and permissions; activate or suspend
accounts; manage system data and catalogues; view platform analytics; review
audit logs; manage system settings and integrations. Backend security must
enforce every permission — hiding a button in the frontend is not
sufficient security.

**Primary user journeys** `VERIFIED REQUIREMENT` (from Activity + Sequence
diagrams):

1. **Student**: register → log in → complete profile → upload CV →
   paste/enter one job description → system parses CV, extracts skills,
   computes weighted match score → student reviews matched/missing skills →
   follows a generated learning path → tracks the application → prepares for
   interview → chats with AI assistant.
2. **Mentor**: log in → view assigned students → review a student's
   CV/match results → write feedback and recommend skills/resources →
   monitor learning-path progress.
3. **Admin**: log in → manage users/roles/permissions → configure system
   settings and catalogue data → view platform analytics and audit logs →
   generate reports.

---

## 2. Requirements Review

### 2.1 Features confirmed in the Assignment 1 document `VERIFIED REQUIREMENT`

Secure registration/login/RBAC · graduate profile (qualifications,
experience, projects, certifications, skills, target career) · CV upload +
text extraction (PDF/DOCX) · job-description input + NLP extraction ·
weighted job-match score with matched/missing skills and explanation · AI
Career Assistant chatbot (explains results, answers questions, generates
interview questions, suggests next actions) · skills-gap dashboard +
learning roadmap (priorities, milestones, progress) · job-application
tracker (status, interviews, assessments, deadlines, notes, reminders) ·
mentor portal (assigned students, feedback, progress reviews,
recommendations) · admin dashboard (user management, settings, audit info,
anonymised usage reports).

**Explicit scope exclusions** `VERIFIED REQUIREMENT`: no auto-submission of
applications, no employment guarantee, no replacing human advisers, no
hiring decisions, no training an LLM from scratch, no recruiter portal, no
payments, no native mobile app, **no direct integration with every job
website**.

### 2.2 Features confirmed in the diagrams `VERIFIED REQUIREMENT`

- Use-case diagrams add: "Search and view jobs" (student), "View career
  progress and analytics", "Receive notifications and reminders".
- System Architecture diagram: 3-tier (React → Spring Boot REST API →
  PostgreSQL/file storage), a separate FastAPI AI/NLP service reached only
  through Spring Boot, and an External Services box (Email/SMS, Job-board
  API, LLM provider) sitting behind Spring Boot/AI service — the frontend
  never talks to them directly.
- ERD/Class diagram: `User` (role enum STUDENT/MENTOR/ADMIN) with optional
  1:1 `StudentProfile`/`MentorProfile`; `CV`, `JobDescription`,
  `MatchAnalysis`, `SkillGap`, `Skill`/`UserSkill`,
  `LearningPath`/`LearningTask`, `JobApplication` (+ `ApplicationStatus`
  enum), `MentorAssignment`, `Feedback` (optionally tied to a
  `MatchAnalysis`), `Notification`.
- Sequence diagram: defines the exact CV-match flow and its **failure
  rule** — validation/parsing/matching errors return an error and do
  **not** create a `MatchAnalysis` row; if only the LLM explanation step
  fails, the deterministic score and recommendations are still returned.
  This is a binding rule for the backend Analysis API.
- Activity diagram: confirms the student journey is linear, with an
  explicit "Ready to apply?" branch back into application tracking.

### 2.3 Features shown only in the prototypes (visual direction, not confirmed requirements) `FUTURE ENHANCEMENT`

Per `docs/README.md` and `CLAUDE.md`, sample names, companies, stats,
streaks and ratings in the prototypes are **demonstration data**, not
requirements:

- Gamification (learning streaks, weekly checkmarks) — no schema exists;
  not built for MVP.
- Certification marketplace with vendor ratings — no schema exists;
  `LearningTask` already covers "recommend a resource"; a rated
  third-party catalogue is a future-version feature.
- Admin "Content Management" / "Integrations" nav items — no corresponding
  entities; covered generically by "Manage system data" / "Configure
  system settings" for MVP.
- Landing page marketing stats/client logos — never hard-coded into the
  app.

### 2.4 Inconsistencies between sources, and how they were resolved

| # | Conflict | Resolution |
|---|---|---|
| 1 | Document scopes CV analysis as one CV vs one pasted job description; diagrams/prototypes show a "Search and view jobs" page and an "optional" Job-board API. | `APPROVED DECISION` Paste/upload only for MVP. "Search and view jobs" becomes a list of the student's own saved job descriptions, not live vacancy search. No external job-board integration. |
| 2 | Prototype shows a persistent AI chat thread with history; ERD has no conversation table. | `APPROVED DECISION` Persist conversations — new `Conversation`/`Message` tables (Section 6). |
| 3 | "Prepare for interviews" is a named use case and nav item; ERD has no interview entity. | `APPROVED DECISION` New `InterviewSession`/`InterviewQuestion` tables so readiness can be tracked on the Progress page. |
| 4 | Mentor dashboard prototype has a "Messages" nav item; ERD only has structured `Feedback`. | `APPROVED DECISION` Feedback only for MVP. No real-time messaging. |
| 5 | `CLAUDE.md` requires private mentor notes never be shown to students, but the ERD's `Feedback` entity has no private/shared distinction. | `APPROVED DECISION` Separate `MentorNote` table, never exposed to student-facing APIs (Section 6). |
| 6 | Original SMART-goal calendar checkpoints (29 May / 4 Sept / 25 Sept 2026) assumed work starting in February; work is only starting now (31 Jul 2026). | `APPROVED DECISION` Project end date (3 Oct 2026) is unchanged. Remaining work is resequenced realistically from the actual start date (Section 19); no claim is made that earlier checkpoints were met. |

### 2.5 Remaining assumptions `TECHNICAL PROPOSAL` (low-risk defaults — flag if disagreed with)

- One `JobDescription` per `MatchAnalysis` run; re-running analysis against
  an edited job description creates a **new** `MatchAnalysis` row (history
  kept, nothing overwritten) — matches the ERD's 0..* relationship.
- CVs are parsed at upload time (extract text once, store in
  `CV.extracted_text`) rather than on every analysis run, so the same CV can
  be matched against multiple job descriptions without re-parsing.
- Learning pilot institution/partner data (mentors, cohorts) is
  administrator-seeded, not self-service organisation signup — the document
  only describes a single-institution pilot (see `UNRESOLVED DECISION` in
  Section 23, Q3).

---

## 3. Proposed Monorepo Structure `TECHNICAL PROPOSAL`

```
gradpath-ai/
├── frontend/                  # React + TypeScript + Vite
│   ├── src/
│   │   ├── app/                # router, providers, layout shells
│   │   ├── pages/               # route-level components, grouped by role
│   │   │   ├── public/
│   │   │   ├── student/
│   │   │   ├── mentor/
│   │   │   └── admin/
│   │   ├── components/          # design-system + reusable UI
│   │   ├── features/            # feature-scoped hooks/state (cv, matching, applications, learning, interview, chat, mentor, admin)
│   │   ├── api/                 # generated/typed API client (from OpenAPI), TanStack Query hooks
│   │   ├── lib/                 # auth state, validation schemas (zod), utils
│   │   └── test/                # test setup, msw handlers
│   ├── e2e/                     # Playwright specs
│   └── public/
├── backend/                   # Spring Boot (Java 21, Maven Wrapper)
│   └── src/main/java/ai/gradpath/backend/
│       ├── controller/ · dto/ · service/ · repository/ · entity/
│       ├── mapper/ · security/ · exception/ · config/ · audit/
│   └── src/main/resources/db/migration/   # Flyway
│   └── src/test/java/...
├── ai-service/                 # Python + FastAPI
│   └── app/
│       ├── api/                 # routers (internal, not public)
│       ├── nlp/                 # CV parser, skill extractor/normaliser
│       ├── matching/             # deterministic weighted matching engine + weight config
│       ├── recommendation/       # skills-gap + learning-path recommender
│       ├── llm/                  # provider abstraction, mock provider
│       └── schemas/              # Pydantic models
│   └── tests/
├── infra/
│   ├── docker/                  # Dockerfiles per service
│   ├── docker-compose.yml
│   ├── aws/                     # EC2/RDS/S3 IaC or setup notes
│   ├── azure/
│   └── nginx/
├── docs/
│   ├── requirements/ diagrams/ prototypes/   # existing
│   ├── architecture/            # this plan's decisions, ADRs, dependency version record
│   ├── api/                     # OpenAPI exports
│   ├── decisions/                # architecture decision records
│   └── progress.md
├── scripts/                    # setup.sh, verify.sh, db-init.sh
└── .github/workflows/
```

---

## 4. Frontend Architecture `TECHNICAL PROPOSAL`

**Routing** (React Router, role-guarded):

- Public: `/`, `/login`, `/register`, `/forgot-password`, `/reset-password`.
- Student (`/app/...`): `dashboard`, `profile`, `cv`, `jobs` (saved job
  descriptions), `analysis/:id`, `applications`, `learning-path`,
  `interview-prep`, `assistant`, `progress`, `notifications`, `settings`.
- Mentor (`/mentor/...`): `dashboard`, `mentees`, `mentees/:id` (tabs:
  overview, CV insights, job match, skills & gaps, feedback), `feedback`,
  `reports`.
- Admin (`/admin/...`): `dashboard`, `users`, `roles-permissions`,
  `system-settings`, `analytics`, `reports`, `audit-logs`.
- A route guard component reads auth state + role and redirects
  unauthorised access — **UX convenience only**; per `CLAUDE.md`, every
  permission is re-enforced by the backend regardless of what the frontend
  hides.

**Design system**: shared `Layout` (role-specific sidebar + topbar, matching
the prototypes' navy/indigo/purple palette), `StatCard`, `ProgressRing`,
`DataTable` (pagination/filter/sort baked in), `Badge`/`StatusPill`,
`FormField` wrappers around React Hook Form + Zod, `EmptyState`,
`ErrorState`, `Skeleton` loaders — built once in `components/`, reused
across student/mentor/admin pages.

**Server state**: TanStack Query for all API reads/writes; query keys
namespaced by feature; mutations invalidate the relevant keys. No
component-level `useEffect` fetching.

**Forms & validation**: React Hook Form + Zod schemas shared between form
validation and (where practical) mirrored on the backend DTO validation.

**Auth state**: access token held in memory (not localStorage) inside an
auth context/store; refresh token flow handled via a silent-refresh
interceptor in the API client (backed by the `refresh_token` table,
Section 6); login/logout/role drives route guarding.

**Responsiveness & accessibility**: Tailwind breakpoints for the
sidebar-to-drawer collapse seen in the prototypes at mobile widths;
semantic HTML; full keyboard navigation on dashboards, tables and the chat
interface; visible focus states.

**Loading/empty/success/error states**: every data-bearing page ships all
four from day one.

---

## 5. Backend Architecture `TECHNICAL PROPOSAL`

Package layout under `ai.gradpath.backend` (per `CLAUDE.md`'s prescribed
layering): `controller` → `dto` (request/response, never expose entities)
→ `service` (business logic, including the failure rule from the sequence
diagram) → `repository` (Spring Data JPA) → `entity` → `mapper` →
`security` (JWT filter, refresh-token rotation logic, `@PreAuthorize` role
checks) → `exception` (global `@ControllerAdvice`, consistent error DTO) →
`config` (CORS, OpenAPI, storage, AI-service client) → `audit` (writes to
the `audit_log` table — Section 6 — for user management, role changes,
mentor access to a student's CV/analysis, account suspension, data
exports).

Module boundaries mirror the System Architecture diagram's
Application-layer boxes: Authentication, User management, Profiles,
CV/Applications, Analysis (orchestrates calls to the AI service and
enforces the failure rule), Learning paths, Mentor services, Analytics,
Notifications. Each is a vertical slice, not one giant service class.

The Analysis service is the only backend component allowed to call the
FastAPI AI service; it validates AI-service responses before persisting
`MatchAnalysis`/`SkillGap`/`MatchSkillEvidence` rows, and it alone is
authoritative for the numeric score (Section 10) — per `CLAUDE.md`
Architecture Rule 7.

---

## 6. Database Design

Extends the approved ERD with the additions from approved decisions and
corrections.

**Core tables (from the approved ERD, unchanged)** `VERIFIED REQUIREMENT`:
`user`, `student_profile`, `mentor_profile`, `mentor_assignment`, `cv`,
`job_description`, `match_analysis`, `skill`, `user_skill`, `skill_gap`,
`learning_path`, `learning_task`, `job_application`, `feedback`,
`notification`.

**Conversation & interview tables** `APPROVED DECISION`:

- `conversation` (`conversation_id` PK, `user_id` FK → user, `title`,
  `created_at`, `updated_at`).
- `message` (`message_id` PK, `conversation_id` FK → conversation, `sender`
  enum `USER`/`ASSISTANT`, `content` text, `created_at`) — index on
  `(conversation_id, created_at)`.
- `interview_session` (`session_id` PK, `student_profile_id` FK,
  `target_role`, `match_analysis_id` FK nullable, `status`, `created_at`).
- `interview_question` (`question_id` PK, `session_id` FK, `question_text`,
  `student_answer` text nullable, `ai_feedback` text nullable,
  `created_at`).

**`match_skill_evidence` — relational replacement for the earlier JSONB
proposal** `APPROVED DECISION`: A normalised, auditable table explaining
exactly why each skill matched or was missing, instead of a JSONB blob on
`match_analysis`.

| Column | Type | Notes |
|---|---|---|
| `evidence_id` | PK | |
| `analysis_id` | FK → `match_analysis` | |
| `skill_id` | FK → `skill` | |
| `match_type` | enum `MATCHED` / `MISSING` / `PARTIAL` | |
| `source_type` | enum `CV` / `JOB_DESCRIPTION` | where the evidence text was found |
| `evidence_text` | text | the CV/job-description snippet that justified the match/gap |
| `requirement_type` | enum `REQUIRED` / `PREFERRED` | as tagged by the NLP step (Section 10) |
| `contribution_score` | numeric | how much this skill's match/mismatch contributed to its category sub-score, for auditability |
| `created_at` | timestamp | |

Index: `(analysis_id)`, unique `(analysis_id, skill_id, match_type)`.
`skill_gap` remains its own table (unchanged from the ERD) because gaps are
aggregated/reported on across students for admin analytics, which a
per-analysis evidence table doesn't replace.

**Security & audit tables (new)** `APPROVED DECISION`:

- `refresh_token` (`token_id` PK, `user_id` FK → user, `token_hash` — the
  raw token is never stored, only a hash, `issued_at`, `expires_at`,
  `revoked_at` nullable, `replaced_by_token_id` nullable self-FK for the
  rotation chain). Unique index on `token_hash`; index on `(user_id,
  revoked_at)` for fast "revoke all sessions" operations.
- `password_reset_token` (`reset_token_id` PK, `user_id` FK → user,
  `token_hash`, `expires_at`, `used_at` nullable, `created_at`). Unique
  index on `token_hash`.
- `audit_log` (`audit_id` PK, `actor_user_id` FK → user nullable for
  system-initiated actions, `action` — e.g. `USER_SUSPENDED`,
  `ROLE_CHANGED`, `CV_ACCESSED_BY_MENTOR`, `LOGIN_FAILED`,
  `PASSWORD_RESET_REQUESTED` — `entity_type`, `entity_id`, `metadata`
  (structured details), `ip_address`, `created_at`). Index on
  `(actor_user_id, created_at)` and `(entity_type, entity_id)`.
- `user.status` — new `AccountStatus` enum column (`ACTIVE` /
  `SUSPENDED`), replacing an implicit boolean; suspension immediately
  blocks login and (via the service layer) revokes all of that user's
  `refresh_token` rows.

**`mentor_note` — private mentor notes, separate from student-visible
`feedback`** `APPROVED DECISION`:

- `note_id` PK, `mentor_profile_id` FK, `student_profile_id` FK,
  `note_text`, `created_at`, `updated_at`.
- This table is **never** included in any student-facing DTO or
  controller — enforced structurally (no student-role controller ever
  queries `MentorNoteRepository`), not just by a visibility flag, to
  minimise the risk of an accidental leak. `feedback` remains the entity
  mentors use for anything intended to be seen by the student.

**Keys, constraints, indexes (beyond what the ERD already shows)**:

- Every FK relationship in the ERD is enforced with a real foreign-key
  constraint; ownership FKs are `NOT NULL` except where the ERD marks them
  optional.
- Unique constraints: `user.email`, `user_skill(student_profile_id,
  skill_id)`, `job_description.application_id` (nullable+unique),
  `skill_gap(analysis_id, skill_id)`, `match_skill_evidence(analysis_id,
  skill_id, match_type)`, `refresh_token.token_hash`,
  `password_reset_token.token_hash`.
- Indexes for lookup-heavy queries: `match_analysis(cv_id)`,
  `match_analysis(job_description_id)`, `job_application(student_profile_id,
  status)`, `notification(user_id, is_read)`,
  `mentor_assignment(mentor_profile_id, status)`, `message(conversation_id,
  created_at)`, `interview_question(session_id)`,
  `mentor_note(mentor_profile_id, student_profile_id)`,
  `audit_log(actor_user_id, created_at)`.
- Audit timestamps: `created_at` on every table; `updated_at` added where
  rows are mutated after creation (`learning_path`, `job_application`,
  `interview_session`, `conversation`, `mentor_note`).

**Flyway strategy**: one migration per logical change
(`V1__init_users_and_profiles.sql`, `V2__cv_and_job_description.sql`,
`V3__match_analysis_and_skills.sql`, `V4__match_skill_evidence.sql`,
`V5__applications_and_learning.sql`, `V6__mentor_and_feedback.sql`,
`V7__mentor_notes.sql`, `V8__notifications.sql`, `V9__conversations.sql`,
`V10__interview_prep.sql`, `V11__security_tokens_and_audit.sql`...). Never
edit an applied migration; later schema changes always get a new `V{n}`
file.

**Ownership & privacy boundaries**: every student-owned row is reachable
only via that student's `user_id`/`student_profile_id`, enforced at the
service layer with an ownership check on every read/write (not just query
filtering). Mentors can read a student's CV/analysis/profile **only**
through an active `mentor_assignment` row; `mentor_note` is structurally
excluded from any student-facing path, resolving the private-notes gap
identified in Section 2.4.

---

## 7. Authentication and Authorisation

- **Registration**: email + password. Self-registration only creates
  STUDENT accounts; MENTOR/ADMIN accounts are created by an admin (prevents
  self-elevation).
- **Login/logout**: Spring Security + JWT. Access token short-lived
  (~15 min); refresh token longer-lived, delivered as an httpOnly secure
  cookie, backed by the `refresh_token` table (Section 6).
- **Password hashing** `VERIFIED REQUIREMENT`: BCrypt, never plain text,
  never logged.
- **Refresh-token rotation & revocation** `APPROVED DECISION`: refresh
  tokens are stored **hashed** (never in plaintext) in `refresh_token`;
  every refresh issues a new token and marks the old row's
  `replaced_by_token_id`/`revoked_at`, so reuse of an old token is
  detectable; logout, password reset, or account suspension revokes all of
  a user's active `refresh_token` rows immediately.
- **RBAC**: `@PreAuthorize` on every controller method, driven by
  `UserRole` (STUDENT/MENTOR/ADMIN); ownership checks (Section 6) layered
  on top for student-private data.
- **Account suspension**: admin sets `user.status = SUSPENDED`; suspended
  users fail login and have all active refresh tokens revoked immediately;
  the action is written to `audit_log`.
- **Password reset**: `password_reset_token` (hashed, time-limited,
  single-use — `used_at` set on consumption); a successful reset revokes
  all existing refresh tokens for that user.
- **Security testing**: authorisation tests per endpoint (wrong role,
  cross-user access to another student's data), password-hash verification,
  refresh-token rotation/reuse-detection tests, token-expiry tests,
  rate-limit tests on login/register/upload/AI endpoints.

---

## 8. CV and Document Storage

- **Storage abstraction** `TECHNICAL PROPOSAL`: a `FileStorageService`
  interface with `LocalDiskStorage` (dev, Docker-mounted volume),
  `S3Storage` (AWS prod), and `AzureBlobStorage` (Azure target)
  implementations selected by Spring profile/config.
- **Allowed types** `APPROVED DECISION`: PDF and DOCX only.
- **Size limit** `APPROVED DECISION`: **5 MB maximum**.
- **Safe naming** `APPROVED DECISION`: uploaded files renamed to a
  generated UUID + original extension before storage; the original
  filename is kept only as metadata (`cv.file_name`), never used as the
  storage path — prevents path traversal.
- **Validation before processing** `APPROVED DECISION`: MIME-type **and**
  file-signature (magic-byte) validation, checked before the file ever
  reaches the AI service; extracted text length-capped before being sent to
  any LLM step.
- **Privacy & retention** `APPROVED DECISION` (storage rule) /
  `UNRESOLVED DECISION` (retention period, Section 23 Q1): CV binaries are
  never stored in a Postgres column — only `file_path`/`file_name`/
  `extracted_text` in `cv`. No public storage access at any point.
  Production CV storage is private. Retention/deletion policy under POPIA
  is an open question.

### File-processing flow (production) `APPROVED DECISION`

Spring Boot owns the stored-file reference and every authorisation decision
about who may read a given CV. The FastAPI AI service **never** receives
raw storage credentials (no S3/Blob access keys, no bucket-wide
permissions). Instead, for each parsing/analysis request Spring Boot
either:

- passes a short-lived, single-use **signed URL** scoped to that one
  object, or
- streams the file bytes to the AI service over the internal network as
  part of the request body/internal API call,

and the AI service discards the content once processing completes — it
holds no independent storage access of its own. This mirrors the System
Architecture diagram (AI service and Data layer are separate boxes, both
reporting up through the Spring Boot Application layer) and keeps the
storage abstraction (Section 8) meaningful: swapping S3 for Blob Storage
never requires AI-service changes.

---

## 9. Hybrid AI Architecture

1. **CV text extraction** — FastAPI parses the CV (received via the
   signed-URL/streamed flow above) into plain text.
2. **Job-description analysis** — NLP extracts required/preferred skills,
   qualifications, experience from the pasted/entered job description text.
3. **Skill extraction & normalisation** — free-text skill mentions are
   mapped to canonical `Skill` catalogue entries via a synonym/alias lookup
   maintained inside the AI service; Spring Boot owns the canonical `skill`
   table.
4. **Deterministic weighted matching** `APPROVED DECISION` — pure
   application code (Section 10), not an LLM call; this is the score
   persisted to `match_analysis.match_score`, backed by
   `match_skill_evidence` rows (Section 6) for auditability.
5. **Skills-gap generation** — missing/weak skills become `skill_gap` rows
   with `priority`/`gap_percentage`.
6. **Recommendations** — the recommendation engine turns gaps into
   `learning_path`/`learning_task` suggestions.
7. **LLM career-assistant context retrieval (RAG)** — when the student
   chats, the backend retrieves their saved profile, latest
   `match_analysis`, and `skill_gap` rows and passes them as grounding
   context to the LLM call, per the Assignment document's explicit RAG
   requirement.
8. **AI-provider abstraction** `TECHNICAL PROPOSAL` — a `LlmProvider`
   interface (`generateExplanation`, `chat`, `generateInterviewQuestions`)
   with `AnthropicProvider`, `BedrockProvider`, `AzureOpenAiProvider`, and a
   `MockProvider` selected by config — mock is the default for local dev
   and all automated tests.
9. **Provider failure handling** `VERIFIED REQUIREMENT` (sequence diagram
   failure rule): validation/parsing/matching failure ⇒ no `MatchAnalysis`
   row, error returned; LLM-explanation-only failure ⇒ score/matched/
   missing skills/recommendations are still returned with a fallback
   templated explanation.
10. **Explainability** — every `MatchAnalysis` is backed by stored,
    reproducible `match_skill_evidence` and `skill_gap` rows, so the UI's
    "Detailed Analysis" tab and the assistant's explanation are always
    grounded in data that already exists.
11. **Deterministic-score guarantee (hard rule)** `APPROVED DECISION`: the
    LLM provider interface has **no** method, parameter, or return path
    that can set or alter the overall score, a category score, a
    matched/missing-skill list, or a `contribution_score`. The LLM is only
    ever given the already-computed results as read-only context and asked
    to *narrate* them in natural language. This is enforced structurally:
    `LlmProvider` methods return `String`/text content only, never a
    numeric or structural match result. **The LLM will not generate or
    modify match scores.**
12. **Prompt-injection & privacy risks**: job-description/CV text is
    untrusted input passed into LLM prompts — treated as data, not
    instructions (structured prompt templates, not string-concatenated
    instructions); no CV content, tokens, or passwords are ever logged; LLM
    calls receive only the minimum profile fields needed for the current
    task.

---

## 10. Job-Match Algorithm Proposal `APPROVED DECISION` (approved starting configuration, not a scientifically validated model)

**Categories & weights** (must total 100%, and must be stored in
configuration — not hard-coded in the matching engine — so they can be
tuned later without a code change):

| Category | Weight |
|---|---|
| Technical Skills | 40% |
| Experience | 20% |
| Education | 15% |
| Projects | 10% |
| Certifications | 5% |
| Soft Skills | 10% |
| **Total** | **100%** |

`TECHNICAL PROPOSAL` (implementation detail): Weights live in
`ai-service/app/matching/weights.yaml` (or equivalent config), loaded at
startup, with the matching engine reading the config rather than
hard-coding percentages — this satisfies "changed without rewriting the
matching engine."

**Required vs preferred** `APPROVED DECISION`: NLP tags each extracted
job-description skill/certification as `REQUIRED` or `PREFERRED` (cue
phrases like "must have"/"nice to have", or bullet-section placement).
Required-item misses weigh more heavily than preferred-item misses within
their category. This distinction applies most directly to Technical Skills
and Certifications; Experience and Education compare stated minimums
against the CV; Projects and Soft Skills are evaluated by
presence/relevance signals rather than an explicit required/preferred
split.

**Synonym/normalisation**: skill alias dictionary (Section 9) applied
before comparison so "JS" and "JavaScript" are treated as the same skill.

**Evidence tracking**: each matched/missing skill is recorded as a
`match_skill_evidence` row (Section 6) — `match_type`, `requirement_type`,
the supporting `evidence_text`, and its `contribution_score` — so the score
is fully auditable and the UI can show *why* a skill matched or didn't.

**Scoring formula**: `overall_score = Σ (category_weight ×
category_sub_score)`, where each `category_sub_score` is computed from
matched vs total required/preferred items in that category (required items
double-weighted within the category, mirroring a human reviewer), capped at
100%.

**Score explanation**: the stored category sub-scores +
`match_skill_evidence` rows are what both the "Match Breakdown" UI and the
LLM explanation step read from.

**Testing strategy**: a fixed table of ~30 CV/job-description pairs with a
manually-assigned expected match tier (matches the document's success
criterion of "80% agreement with manual reviews on 30 CV/job-description
pairs") run as an automated regression test against the matching engine.

**Preventing LLM-generated fake scores** — restated as a hard rule, see
Section 9.11: `match_score`, category scores, matched/missing-skill lists,
and `contribution_score` values are written **exclusively** by the
deterministic matching-engine service. The LLM may only explain results
that already exist in the database; it is never in the write path for any
numeric or structural match result. **Match scores will always be
calculated by deterministic application code.**

---

## 11. REST API Conventions `TECHNICAL PROPOSAL`

- All public endpoints under `/api/v1/...`; the internal Spring Boot →
  FastAPI contract lives under a separate non-public base path (e.g.
  `/internal/v1/...`) reachable only from the backend network, never the
  frontend, and never carrying raw storage credentials (Section 8).
- Request/response DTOs only — entities never serialise directly.
- Bean Validation annotations on every request DTO; validation errors
  return a consistent `400` error object.
- Pagination: `page`/`size` query params, response envelope `{ content,
  page, size, totalElements, totalPages }` for every list endpoint.
- Filtering/sorting: consistent `sort=field,direction` and
  resource-specific filter query params. Students may search and filter
  their own saved jobs and applications through these conventions.
- Error format: `{ timestamp, status, error, message, path }` — `message`
  is always a safe, user-facing string; stack traces never leave the
  backend.
- OpenAPI/Swagger auto-generated from annotated controllers; exported spec
  checked into `docs/api/`.
- Internal AI-service API: FastAPI documents itself via its built-in
  OpenAPI/Swagger UI, restricted to internal network access only.

---

## 12. Testing Strategy

| Layer | Tooling | Focus |
|---|---|---|
| Frontend unit | Vitest | hooks, utils, zod schemas |
| Frontend component | React Testing Library | forms, dashboards, chat UI, loading/empty/error states |
| Backend unit | JUnit + Mockito | services (Analysis failure rule, RBAC-adjacent logic, refresh-token rotation) |
| Backend integration | JUnit + Testcontainers (Postgres) | repositories, Flyway migrations apply cleanly |
| AI-service | Pytest | NLP extraction, matching engine (the 30-pair regression set from Section 10), mock LLM provider |
| Role & permission | JUnit + Playwright | every protected endpoint denies wrong-role and cross-user access; mentor cannot read `mentor_note` via any student-facing path |
| File upload | JUnit + Playwright | type/size rejection, safe renaming, path-traversal attempts rejected |
| Playwright E2E | Playwright | the important workflows listed in `CLAUDE.md` |
| Docker/health | scripted checks | each container's health endpoint responds after `docker compose up` |
| Production smoke | scripted checks | post-deploy: login works, DB migration applied, AI service reachable, HTTPS cert valid |

**Deployment gate** `APPROVED DECISION`: production deployment requires
**all** required automated tests and **all** security-critical tests
(auth, RBAC, ownership, file-upload validation) to pass — not a percentage
threshold. The document's "≥90%" figure is a pilot **user-evaluation/
usability** success criterion (participants rating the system useful/easy
to use), not a permitted automated-test pass rate for shipping code.

---

## 13. Local Development Strategy

- **Services**: `postgres`, `backend` (Spring Boot), `ai-service`
  (FastAPI), `frontend` (Vite dev server), all via `docker-compose.yml`.
- **Ports** `TECHNICAL PROPOSAL`: frontend `5173`, backend `8080`,
  ai-service `8000`, postgres `5432`.
- **Env files**: `.env.example` at repo root and per-service; real `.env`
  files gitignored, never committed.
- **Startup**: `docker compose up -d postgres` → Flyway migrates
  automatically on backend startup → `docker compose up` for the rest.
- **Shutdown**: `docker compose down` (`-v` only when intentionally wiping
  local DB data).
- **DB initialisation**: Flyway handles schema; a separate repeatable seed
  migration loads non-production sample data for local dev only.
- **Verification script**: `scripts/verify.sh` — lints + type-checks
  frontend, runs backend `./mvnw verify`, runs `pytest` in ai-service,
  confirms Docker health endpoints.

---

## 14. Git and GitHub Workflow

- `develop` is the normal working branch; `main` is protected — no direct
  commits/pushes.
- Feature branches (`feature/xyz`) for large/risky milestones, merged into
  `develop` via PR.
- Conventional Commits (`feat:`, `fix:`, `test:`, `docs:`, `chore:`).
- GitHub Actions (added in the Foundation milestone): lint + typecheck +
  test for each of the three services on every push/PR, gating merge.
- PR process: PR description states what changed and why, links the
  relevant milestone; CI must pass before merge; no force-push, no history
  rewriting on shared branches.
- Secret prevention: `.gitignore` covers `.env*` (except `.example`
  files), `*.pem`, build artifacts.
- **Per-milestone rule** `APPROVED DECISION` — see Section 18.

---

## 15. AWS Deployment Architecture (first production target)

- **EC2**: hosts the Spring Boot backend + FastAPI AI service (containers
  via Docker Compose, or ECS later), behind Nginx.
- **RDS PostgreSQL**: managed DB, **private networking only**, automated
  backups enabled, never publicly reachable.
- **S3**: private bucket for CV storage, accessed only via signed requests
  from the backend's `S3Storage` implementation — never a public bucket.
- **Networking/security groups** `APPROVED DECISION` (strengthened from the
  original proposal):
  - Only ports **80 and 443** are exposed publicly on the EC2 instance.
  - PostgreSQL (RDS), the Spring Boot internal port, and the FastAPI port
    are **never** publicly accessible — reachable only from within the
    VPC/security group.
  - Server administration prefers **AWS Systems Manager Session Manager**
    (no inbound SSH port needed at all). If SSH is used as a fallback, port
    22 is restricted to a single approved, fixed administrator IP — never
    `0.0.0.0/0`.
  - RDS security group allows Postgres inbound only from the
    EC2/application security group.
- **Nginx**: reverse proxy + TLS termination in front of the backend;
  serves the built frontend static assets or fronts a separate static
  host.
- **HTTPS**: Let's Encrypt or an ACM-issued cert; HTTP → HTTPS redirect.
- **Secrets**: AWS Secrets Manager (or SSM Parameter Store) for DB
  credentials, JWT signing key, LLM provider API key — never in `.env`
  files on the server or in the repo.
- **Backups**: RDS automated daily snapshots + point-in-time recovery; S3
  versioning enabled on the CV bucket.
- **Logging/monitoring**: CloudWatch for application/container logs and
  basic EC2/RDS metrics.
- **CI/CD**: GitHub Actions builds images and deploys only after the full
  required + security-critical test gate (Section 12) passes; deployment is
  a protected-branch-triggered or manual-approval step, not automatic on
  every commit.

---

## 16. Azure Equivalent `FUTURE ENHANCEMENT` (target for continuation after the academic deadline unless reprioritised sooner)

- **Compute**: Azure VM (mirrors the EC2 setup) or Azure Container Apps.
- **Azure Database for PostgreSQL** (Flexible Server): private access
  only, automated backups.
- **Blob Storage**: private container for CVs via the same
  `AzureBlobStorage` implementation of `FileStorageService` — no
  application code changes needed, only config.
- **Networking**: VNet + NSG rules mirroring the AWS boundaries (80/443
  public only; DB reachable only from the app tier; SSH/RDP avoided in
  favour of Azure Bastion or similar where possible).
- **Secrets**: Azure Key Vault.
- **Deployment compatibility**: because storage and secrets are behind
  interfaces, and the app is fully Dockerised, the same images deploy to
  either cloud with only config differences. The assessed prototype only
  needs to be reachable on **one** production target (AWS, Section 15) by
  3 Oct 2026; Azure deployment is not required for the assessed MVP.

---

## 17. Dependency Version Policy `APPROVED DECISION`

During implementation:

- Select the current **stable, supported** release of each major
  dependency (Java/Spring Boot, Node/React/Vite, Python/FastAPI,
  PostgreSQL, Docker base images, etc.) from its official documentation at
  the time that milestone is built — never an unverified, deprecated, or
  invented version number.
- **Pin** exact versions in `pom.xml`, `package.json`, and
  `requirements.txt`/`pyproject.toml` (no open-ended ranges like `^` for
  anything security-sensitive).
- **Commit lock files** (`package-lock.json`, Maven's resolved dependency
  tree via `mvnw`, `requirements.txt` or `poetry.lock`) so builds are
  reproducible.
- **Document the selected versions** in `docs/architecture/` (e.g. a short
  "Technology Versions" record) at the point each is introduced, so later
  contributors know what was chosen and why.

---

## 18. Milestone Completion Rule `APPROVED DECISION`

Every milestone in Section 19 is only considered done when **all** of the
following have happened, in order:

1. `scripts/verify.sh` runs and passes.
2. All tests relevant to that milestone (Section 12) pass — including any
   security-critical tests it introduces.
3. `docs/progress.md` is updated to reflect what was actually completed.
4. The work is committed as its own commit(s) (Conventional Commits
   style), separate from other milestones' work.
5. The commit is pushed only to `develop` or an approved feature branch —
   never directly to `main`.

No milestone is reported as "complete" if any of these five steps was
skipped.

---

## 19. Realistic Remaining Implementation Schedule (31 Jul 2026 → 3 Oct 2026)

The approved project window is 3 Feb – 3 Oct 2026, but implementation only
began after the planning session on 31 Jul 2026, leaving roughly 9.5 weeks.
This section gives a realistic sequence for that remaining time, split into
**MVP-required** and **future-continuation** items, with the highest-
priority foundation-through-dashboards work front-loaded.

### 19.1 Features required for the assessed MVP `VERIFIED REQUIREMENT` (essentially the Assignment 1 feature list)

Foundation · authentication & RBAC · student profile · CV upload/parsing ·
job-description input · deterministic weighted matching with explanation ·
skills-gap dashboard · learning roadmap · application tracker · AI Career
Assistant (chat + interview-question generation) · interview preparation
tracking · student progress view · mentor portal (assigned students,
CV/match review, feedback) · admin portal (user/role management,
analytics, audit log) · baseline security hardening · one production
deployment (AWS) reachable over HTTPS.

### 19.2 Features that may continue after the academic deadline `FUTURE ENHANCEMENT`

Azure deployment (Section 16) · advanced/customisable analytics and
exportable reports beyond the basic admin dashboard numbers · fully
automated CI/CD (auto-deploy on every merge, blue/green, etc.) ·
gamification and certification-marketplace UI (Section 2.3) · job-board
integration (Section 2.4 #1) · load testing/scaling beyond pilot size ·
richer RAG (e.g. summarising long conversation history) beyond the basic
profile/analysis/gap context.

### 19.3 Sequenced milestones with target windows

The original SMART-goal checkpoints (29 May / 4 Sept / 25 Sept 2026) are
kept as **reference markers** from the approved proposal, not as claims
that they were met — the sequence below is what is actually achievable
from the real implementation start date. No claim is made that unfinished
work was completed in earlier months.

| Milestone | Scope (highest priority first) | Target window |
|---|---|---|
| **M0 — Foundation** | Scaffolding only (Section 20) — no business logic | 31 Jul – 5 Aug 2026 (~1 week) |
| **M1 — Authentication & RBAC** | Register/login/refresh/logout, hashed passwords, `refresh_token`/`password_reset_token`, RBAC, account suspension | 6 – 14 Aug 2026 |
| **M2 — Student Profile & CV Handling** | Profile CRUD, CV upload with storage abstraction, parsing, safe file handling | 15 – 21 Aug 2026 |
| **M3 — Deterministic Matching** | Job-description input, matching engine + weights config, `match_skill_evidence`, `skill_gap`, Analysis API + failure rule, CV Match Analysis page | 22 Aug – 3 Sept 2026 |
| **M4 — Learning Paths & Application Tracking** | Recommendation engine, learning-path UI; job-application CRUD/status/reminders | 4 – 14 Sept 2026 |
| **M5 — Mentor Portal & Admin Portal (core dashboards)** | Assigned-student view, CV/match review, feedback + `mentor_note`; admin user/role management, analytics, audit-log viewer | 15 – 21 Sept 2026 |
| **M6 — AI Career Assistant & Interview Prep** | Conversation/message persistence, RAG context, mock + one real LLM provider, interview-session generation | 22 – 26 Sept 2026 |
| **M7 — Progress Analytics, Hardening & AWS Deployment** | Progress aggregation view; rate limiting, CORS lockdown, full required + security-critical test pass (Section 12); AWS deploy (Section 15); production smoke tests; user guide/technical docs | 27 Sept – 3 Oct 2026 |

**Honest risk note**: compressing the document's original Goal-1
(backend/DB/auth foundation) and Goal-2 (analysis, matching, gaps,
roadmap, AI assistant, mentor portal, admin dashboard) scope into ~9.5
weeks instead of the originally planned ~30 weeks is aggressive for full
test coverage and a 20-student/2-mentor pilot. If M0–M7 slip, the features
in 19.2 are the first candidates to defer — not the 19.1 list, and not the
security/testing steps in Sections 12/18, which are non-negotiable per
`CLAUDE.md`.

---

## 20. Foundation Milestone (M0) — Detailed

**Goal**: a runnable, empty-but-correct skeleton for all three services,
wired together, with CI enforcing quality from commit one — **nothing
user-facing yet**. `APPROVED DECISION`: M0 is foundation-only and contains
no business functionality.

**M0 may create:**

- `frontend/`: Vite + React + TypeScript scaffold; Tailwind configured
  with the navy/indigo/purple palette as design tokens; React Router with a
  placeholder route tree (Section 4); ESLint + Prettier; a single smoke
  test (Vitest) and a placeholder Playwright spec that loads the home page.
- `backend/`: Spring Boot (Java 21) via Maven Wrapper;
  `spring-boot-starter-web`, `-security`, `-data-jpa`, `validation`; Flyway
  configured against `postgres`; a `GET /actuator/health` endpoint; package
  skeleton per Section 5 (empty but present); one passing JUnit test.
- `ai-service/`: FastAPI scaffold; Pydantic; a `GET /health` endpoint;
  `ruff`/`black` configured; one passing Pytest test; the `LlmProvider`
  interface + `MockProvider` stub (used by later milestones, not wired to
  anything user-facing yet).
- `postgres`: Dockerised, with the first Flyway migration
  (`V1__init.sql`) creating just the `user` table (columns present, but no
  registration endpoint yet) so the health check has something real to
  touch.
- `docker-compose.yml` bringing up all four services with correct
  networking, healthchecks, and named volumes.
- `.env.example` at root and per-service.
- Linting/formatting configured and passing for all three services.
- `scripts/verify.sh` running lint+typecheck+test for all three services
  plus a Docker-health check.
- `.github/workflows/ci.yml`: the same checks `verify.sh` runs, on
  push/PR to `develop`/`main`.
- `docs/architecture/` — this plan's key decisions plus the
  dependency-version record (Section 17); update `docs/progress.md`.

**M0 must NOT create** `APPROVED DECISION` (explicit exclusion):
registration/login endpoints or UI, CV upload/analysis, dashboards,
chatbot behaviour, mentor/admin functionality, or any other business
logic. Those begin at M1 onward (Section 19.3).

**Verification**: `docker compose up` brings up all four containers
healthy; each service's health endpoint returns 200; `scripts/verify.sh`
exits 0; GitHub Actions run is green on the PR; Section 18's five-step
completion rule is followed before M0 is marked done.

---

## 21. Risks and Mitigations

| Risk | Mitigation |
|---|---|
| Technical complexity (3 services + AI + 2 cloud targets) | Strict milestone sequencing (Section 19); storage/AI-provider abstractions isolate cloud-specific and provider-specific code; Azure deployment deferred to `FUTURE ENHANCEMENT` (Section 16) |
| Schedule compression (~9.5 weeks remaining vs ~30 originally planned) | Section 19.1/19.2 split protects the assessed-MVP feature list; Section 19.2 items are the deferral candidates, not core features or security/testing steps |
| AI cost (LLM calls per chat/explanation/interview question) | Mock provider default for dev/test; real-provider calls only in staging/prod; context payloads capped (Section 9) |
| Cloud cost | Single small EC2/RDS instance for the pilot scale (≤20 students + 2 mentors); no auto-scaling infra needed yet |
| Personal-data protection (POPIA) | Least-privilege ownership checks (Section 6), no CV binaries in DB, no sensitive data in logs, consent captured at registration, retention policy open (Section 23 Q1) |
| CV storage | Storage abstraction (Section 8) isolates dev-vs-prod risk; S3/Blob is private, never public; AI service never holds raw storage credentials (Section 8) |
| Unreliable external services (LLM provider) | Deterministic score/gap/recommendation pipeline never depends on the LLM; failure rule (Section 9) keeps the core feature working when only the LLM step fails |
| Generated-code quality | `scripts/verify.sh` + CI gate every milestone (Section 18); no milestone is "done" without its stated tests passing |
| Test coverage | Every milestone in Section 19 ships its own tests; deployment additionally requires the full required + security-critical gate (Section 12) |
| Deployment risk | Docker Compose parity between local/staging/prod; smoke tests gate production traffic; least-privilege AWS networking (Section 15) |
| Accidental private-data leak | `mentor_note` structurally excluded from student-facing code paths (Section 6); role/permission tests assert this explicitly (Section 12) |

---

## 22. Classification Summary

**`VERIFIED REQUIREMENT`** (from the Assignment 1 document, diagrams, or
prototypes; not open to reinterpretation without project-owner approval):
Sections 1, 2.1, 2.2, the core ERD tables in Section 6, the
sequence-diagram failure rule (Sections 2.2, 9.9), the 3 Feb – 3 Oct 2026
project window.

**`APPROVED DECISION`** (approved by the project owner): the four original
scope answers (job search, chat persistence, interview-prep persistence,
feedback-only mentoring) plus all corrections in this revision —
`MatchSkillEvidence` table, `refresh_token`/`password_reset_token`/
`audit_log`/account-status, `mentor_note`, the six-category weight table,
the deterministic-score hard rule, 5 MB CV limit, the corrected
file-processing flow, the corrected AWS network posture, the corrected
test-pass deployment gate, the dependency-version policy, the milestone
completion rule, and the MVP-vs-future feature split (Section 19).

**`TECHNICAL PROPOSAL`** (recommended defaults, not written in any source):
local dev port numbers (Section 13), weight-config file location
(Section 10), the `JobDescription`-per-run/CV-parsed-once assumptions
(Section 2.5), the monorepo structure (Section 3), frontend/backend
architecture details (Sections 4–5), the storage-abstraction implementation
(Section 8), REST API conventions (Section 11).

**`FUTURE ENHANCEMENT`** (deliberately deferred): Azure production
deployment (Section 16), gamification/certification-marketplace UI
(Section 2.3), job-board integration (Section 2.4 #1), advanced
analytics/reporting polish, fully automated CI/CD, load testing beyond
pilot scale (Section 19.2).

**`UNRESOLVED DECISION`** (need project-owner input before the relevant
milestone): Section 23, below.

---

## 23. Questions Requiring a Decision `UNRESOLVED DECISION`

These matters are intentionally left open. No answer has been chosen on
the project owner's behalf.

1. **CV retention/deletion**: what should happen to a student's CV file
   and extracted text when they delete their account or request data
   deletion under POPIA — hard delete immediately, or a retention window
   first? **Not decided.**
2. **First real LLM provider**: which of Anthropic / Amazon Bedrock /
   Azure OpenAI should be wired up first alongside the mock provider
   (Section 9), given AWS is the first production target? **Not decided.**
3. **Pilot data**: should the pilot mentor/student accounts (≥20 students,
   2 mentors per the document's success criteria) be admin-created ahead
   of the pilot, or is self-registration with admin approval preferred?
   **Not decided.**

---

## Approved-decision quick-reference (Checkpoint 6B confirmation)

The following approved decisions from Sections 1–22 above are restated here
as an explicit checklist, confirming they are captured in this saved plan:

- The MVP will not use a live external job-board API (Section 2.4 #1).
- Students will paste, enter or upload job descriptions (Section 2.4 #1).
- Students may search and filter their own saved jobs and applications
  (Section 11).
- AI conversations will be saved for authenticated users (Section 2.4 #2,
  Section 6).
- Interview preparation will use structured `InterviewSession` and
  `InterviewQuestion` entities (Section 2.4 #3, Section 6).
- Mentor communication will use structured feedback, not real-time
  mentor-student messaging (Section 2.4 #4).
- Private mentor notes will use a separate `MentorNote` entity
  (Section 2.4 #5, Section 6).
- `MatchSkillEvidence` will be a relational entity rather than a JSONB
  matched-skills field (Section 6).
- `RefreshToken`, `PasswordResetToken` and `AuditLog` will be included
  (Section 6).
- Stored refresh tokens will be hashed, revocable and rotated (Section 7).
- Match scores will always be calculated by deterministic application code
  (Section 9.4, Section 9.11, Section 10).
- The LLM will not generate or modify match scores (Section 9.11).
- Match-score weights will start with: Technical skills 40%, Experience
  20%, Education 15%, Projects 10%, Certifications 5%, Soft skills 10%
  (Section 10).
- The weights total 100% and will be configurable (Section 10).
- Required skills will affect the score more strongly than preferred
  skills (Section 10).
- CV uploads will accept PDF and DOCX only (Section 8).
- The MVP CV limit will be 5 MB (Section 8).
- CV files will use MIME-type and file-signature validation (Section 8).
- Stored filenames will use generated UUID values (Section 8).
- Production CV storage will be private (Section 8, Section 15).
- PostgreSQL will not store CV binary content in normal database columns
  (Section 8).
- Spring Boot will control file authorisation and storage references
  (Section 8).
- The AI service will not receive unrestricted cloud-storage credentials
  (Section 8).
- All required tests and all security-critical tests must pass before
  production deployment (Section 12).
- AWS Systems Manager Session Manager is preferred for administration
  (Section 15).
- SSH, when needed, must be restricted to an approved fixed IP
  (Section 15).
- Only ports 80 and 443 will be publicly accessible (Section 15).
- RDS PostgreSQL, Spring Boot internal ports and FastAPI ports will not be
  publicly exposed (Section 15).
- M0 is foundation-only and contains no business functionality
  (Section 20).
- The academic project period remains 3 February 2026 to 3 October 2026
  (Context, Section 1).
- The remaining implementation sequence is realistic and does not claim
  that unfinished work was completed in past months (Section 19.3).
