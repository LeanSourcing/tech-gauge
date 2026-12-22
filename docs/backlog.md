# TechGauge – Backlog

**Last synchronized:** 2026-12-22, against commit `6b93b1e`.
**Source of truth:** the code, migrations and tests. `docs/development-roadmap.md` defines phases; this file defines tickets.

Status values: 🟢 `Done` (committed, reviewed and approved by the developer), `In Review` (committed and built, awaiting developer approval), `In Progress` (uncommitted work), 🔵 `Ready` (all dependencies met), 🟡 `Planned` (dependencies not met), 🔴 `Blocked`, ⚪ `Deferred`.

Priority values: Critical, High, Medium, Low.

---

## 1. Overall progress

| Phase | Chapter | State |
|---|---|---|
| 0 | FND – Foundation | Backend and frontend skeletons exist. Frontend foundation Done (FRN-02, Step 7, `2b6a587`). |
| 1 | DBI – Database and infrastructure | Implemented (PostgreSQL, Liquibase, Testcontainers). Migrations 001 (seniority levels), 002 (competencies), 003 (engineering roles), 004 (question bank), 005 (users) and 006 (refresh tokens, `app_user.tokens_valid_from`), all applied to the Compose database. Migration 007 (development seed data, context `seed`, local profile only) in Step 14. Seed migrations since: 008 (questions, Step 17) and 010 (interview templates, Step 20). |
| 2 | SEC – Authentication and authorization | Backend Done. Own accounts with JWT access tokens and rotated refresh tokens, multiple roles (decided 2026-12-18, D1-D19). Step 5 (users, `4b4e4b5`) and Step 6 (login, `14b87bb`) Done. Open: SEC-08 (screens, with the frontend) and SEC-09 (role matrix with real tokens). |
| 3 | SEN, COM, ROL | Backend Done (Steps 1-3). Admin screens (FRN-03): seniority levels Done (Step 8, `69f9f4c`), competencies Done (Step 9, `4406e52`), engineering roles Done (Step 10, `8d0c55e`). |
| 4 | QBK – Question bank | Backend Done (Step 4, QBK-01 to QBK-07). Screens (FRN-04): Step 11 (questions) Done (`b0ebba0`); Step 12 (versions) Done (`53bc1de`). Phase 4 Done. |
| 5 | TPL | Planned on 2026-12-20; backend done as Step 19 (`6531858`); seed done as Step 20 (`806b02d`); screens done as Step 21 (`2ab26a6`); editors done as Step 22 (`4cc0f0e`). Phase 5 Done. |
| 6 | CAN | Planned on 2026-12-21 (C1-C9); backend done as Step 23 (`2e72ce6`); seed done as Step 24 (`55b45be`); candidate screens done as Step 25 (`9e98694`); application screens done as Step 26 (`6de5dac`). Phase 6 Done; CAN-D deferred (Q-09). |
| 7 | INT | Planned on 2026-12-21 (I1-I10); backend for HR done (Step 27, `c0b7bdc`, checked live); interviewer backend done (Step 28, `c61f8e9`, checked live); seed done (Step 29, `23e343d`, checked in the developer's database); HR list, details and status screens done (Step 30, `2ac2763`, checked live); HR forms done (Step 31, `5ed3eea`, checked live); interviewer screens done (Step 32, `d924c47`, checked live). Phase 7 Done. |
| 8 | EVA | Planned on 2026-12-22 (E1-E11, Steps 33-37); interviewer's evaluation backend done (Step 33, `6b93b1e`, checked live); HR's evaluations and scoring implemented (Step 34, not yet committed). |
| 9-11 | RPT, AUD, AI | Not started. |

The Phase 2, 3 and 4 backends are complete: Step 1 (`2f04c21`), Step 2 (`f42240c`), Step 3 (`f2f16c9`), Step 4 (`16954f6` and `a63c742`), Step 5 (`4b4e4b5`) and Step 6 (`14b87bb`), each reviewed and approved by the developer. The latest `gradlew clean build` passed 485 of 485 tests. Build and review evidence was supplied by the coordinator; the planner did not run builds.

---

## 2. Chapters and tickets

### FND – Foundation (Phase 0)

| ID | Title | Priority | Status | Evidence / notes |
|---|---|---|---|---|
| FND-01 | Spring Boot backend (Java 25, Gradle, properties, Actuator, logging) | Critical | 🟢 Done | `backend/build.gradle`, `BackendApplication`, `application*.properties`, `BackendApplicationTests`. Committed in the initial setup and Step 1 commits. |
| FND-02 | React + Vite + TypeScript frontend skeleton | Critical | 🟢 Done | `frontend/` contains the Vite template, `App.test.tsx` and `vite.config.ts`. No feature folders yet. |
| FND-03 | Repository hygiene (`.gitignore`, README, CLAUDE.md, `.env.example`, docs) | Critical | 🟢 Done | All files tracked. README describes local run. |
| FND-04 | Frontend lint | Medium | 🟢 Done | Approved by the developer on 2026-12-18. Cause: Windows Smart App Control blocks oxlint's unsigned native module; it has no per-file exceptions, so IT cannot allow-list it. ESLint was considered but `typescript-eslint` does not support TypeScript 7. Solution: `npm run lint:docker` runs oxlint in a Linux container, and `.github/workflows/frontend.yml` runs lint, tests and build in CI (brings part of the Phase 10 CI task forward). Verified locally in Docker; the first GitHub Actions run is still pending. |
| FND-05 | Common API building blocks (RFC 9457 problems, `PageQuery`/`PageResponse`, `SearchPattern`, `TextRules`, shared exceptions, `ChangeStatusRequest`) | Critical | 🟢 Done | `backend/.../common/*`. Tests: `ApiExceptionHandlerTests`, `PageQueryTests`, `SearchPatternTests`, `TextRulesTests`. |
| FND-06 | Record the decision on Lombok (not used), JSpecify `@NullMarked` (undecided) | Low | 🟢 Done | Decided by the developer on 2026-12-18: Lombok is not added for now; entities keep hand-written, package-private accessors and DTOs use records. The `@NullMarked` question remains open as Q-05. |

### DBI – Database and infrastructure (Phase 1)

| ID | Title | Priority | Status | Evidence / notes |
|---|---|---|---|---|
| DBI-01 | PostgreSQL via Docker Compose (port 5433), env-based credentials | Critical | 🟢 Done | `compose.yaml`, `.env.example`. |
| DBI-02 | Liquibase master changelog, `ddl-auto=validate` | Critical | 🟢 Done | `db.changelog-master.yaml` includes migrations 001 to 003. |
| DBI-03 | Testcontainers integration test base | Critical | 🟢 Done | `TestcontainersConfiguration`. Persistence and concurrency tests use it. |
| DBI-04 | Rotate the database password exposed in commit `b4b76ae` | High | 🟢 Done | Closed by the developer on 2026-12-18 as an accepted risk: the password belongs to the local development database only and is not used elsewhere. It was not rotated and remains in Git history. Current files contain no credentials. |

### SEC – Authentication, authorization and users (Phase 2)

Status: authentication approach decided by the developer on 2026-12-18 (Q-01): TechGauge manages its own accounts. Users log in with email and password; the backend issues a JWT access token and a refresh token (developer's decision on 2026-12-18, replacing an earlier session-cookie proposal). There is no external identity provider and no Keycloak. Users can have several application roles (Q-06). One new dependency, `spring-boot-starter-oauth2-resource-server` (approved); BCrypt is part of Spring Security. Decisions D1-D19 below were approved by the developer on 2026-12-18, including the 10-second grace period (D13); implementation is split into Step 5 (users) and Step 6 (login), each reviewed and approved before the next.

**Accounts and roles**
- D1 Module: package `user` owns accounts and roles (entity, repository, service, user administration API, `UserAccountLookup` contract). Package `security` owns login, tokens, refresh, logout and the current user; it uses `UserAccountLookup`. `security` and `user` then refer to each other (the annotations one way, the lookup the other); this cycle is accepted and documented.
- D2 Tables (migration 005): `app_user` (`user` is reserved in PostgreSQL): id, email (stored in lowercase, unique, at most 254), first_name and last_name (100 each, required), password_hash, must_change_password, password_changed_at, failed_login_attempts, locked_until, active, version, created_at, updated_at. `app_user_role` (user_id, role, assigned_at), primary key (user_id, role), check on the four role codes. No `external_id` until SSO is needed (a later migration).
- D3 Roles: the four application roles are a code enum (HR, INTERVIEWER, TECHNICAL_ADMIN, HIRING_MANAGER) because the authorization annotations refer to them; `database-design.md` §4.2 ROLE table is not created. A user has one to four roles. Access is removed by deactivating the user, never by deleting. `assigned_by` waits for audit logging (Phase 10).
- D4 Passwords: hashed with Spring's delegating encoder (BCrypt, `{bcrypt}` prefix, so the algorithm can change later). Length 12 to 64 characters and at most 72 UTF-8 bytes (the BCrypt limit). Must differ from the email. No composition rules. Passwords and hashes are never returned or logged.
- D5 Temporary passwords: an administrator sets the initial password and resets forgotten ones; both are temporary (`must_change_password`). There is no email-based reset. Until the user changes it, the access token grants no application roles, so only `GET /me`, the password change, refresh and logout work.
- D6 First administrator: at startup, if no active TECHNICAL_ADMIN exists and `TECHGAUGE_ADMIN_EMAIL` and `TECHGAUGE_ADMIN_PASSWORD` are set, that account is created with TECHNICAL_ADMIN and a temporary password. Otherwise a warning is logged. Nothing in code or Git; `.env.example` gets empty entries.
- D7 Last administrator: at least one active TECHNICAL_ADMIN must remain. An administrator cannot deactivate themselves or remove their own TECHNICAL_ADMIN role. The check locks the active administrator rows, so two concurrent demotions cannot both succeed.

**User administration API** (TECHNICAL_ADMIN only, per `api-design.md` §8)
- D8 `GET /users` (paged; filters `role`, `active`, `search` on name and email; sort by `lastName` (default), `email`, `createdAt`), `GET /users/{id}`, `POST /users` (email, names, roles, temporary password), `PUT /users/{id}` (email, names, version), `PUT /users/{id}/roles` (roles, version), `PATCH /users/{id}/status` (active, version), `POST /users/{id}/password-reset` (temporary password, version; also clears a lockout). All changes use the version check as in the other modules. Responses never contain password data; they show `mustChangePassword` and whether the account is locked.

**Login and tokens** (choices approved by the developer on 2026-12-18: the dependency, HS256, 15 minutes and 8 hours, the per-request check)
- D9 Access token: a JWT signed with HS256, valid for 15 minutes. Claims: `sub` (user ID), `roles`, `mustChangePassword`, `iat`, `exp`. Created and checked with `spring-boot-starter-oauth2-resource-server` (approved new dependency; Spring's JWT support, no third-party JWT library). The key comes from `TECHGAUGE_JWT_SECRET` (at least 256 bits); the backend refuses to start without it. Tests use a generated key; `.env.example` gets an empty entry. Changing the key logs everybody out.
- D10 Refresh token: a random 256-bit value, not a JWT. Valid for 8 hours from login; using it does not extend that. Stored only as a SHA-256 hash in `refresh_token` (migration 006: id, user_id, family_id, token_hash unique, expires_at, used_at, revoked_at, created_at). Every login starts a family.
- D11 In the browser: the access token is kept in memory only (never in `localStorage`) and sent as `Authorization: Bearer`. The refresh token is a cookie: `HttpOnly`, `SameSite=Strict`, path `/api/v1/auth`, `Secure` except in the local profile. After a page reload the frontend calls `/auth/refresh`.
- D12 Endpoints: `POST /auth/login` (public; email and password; returns the access token, its expiry and the current user, and sets the refresh cookie), `POST /auth/refresh` (public; uses the cookie; returns a new access token and rotates the cookie), `POST /auth/logout` (revokes the family and clears the cookie; 204), `GET /me` (current user with roles and `mustChangePassword`), `PUT /me/password` (current and new password; returns new tokens). `GET /me/permissions` is dropped until resource-level permissions exist.
- D13 Rotation: each refresh marks the used token and issues a new one in the same family. If a used token comes back after a 10-second grace period, the whole family is revoked (likely theft) and the caller gets 401. Within the grace period the request gets a fresh access token without another rotation, so two tabs refreshing at once are not logged out. The frontend also runs only one refresh at a time. Expired and revoked tokens are deleted by a daily cleanup job.
- D14 CSRF and CORS: the backend becomes stateless (no HTTP session) and CSRF protection is switched off, because another site cannot add the `Authorization` header. The refresh cookie is protected by `SameSite=Strict` and its path. The frontend is served from the same origin (Vite proxy locally), so no CORS configuration is needed. The modules' "writes require a CSRF token" tests become "requests require a valid token" (missing, expired, wrong signature).
- D15 Failed logins: always 401 with the same message ("Invalid email or password."), also for unknown, locked and deactivated accounts. After 5 consecutive failures the account is locked for 15 minutes. The counter is updated with a single atomic SQL update, so concurrent attempts are all counted; a successful login and a password change reset it. Rate limiting per IP is left to the reverse proxy (Phase 10). Accepted risk until then: anyone who knows an email can keep that account locked, also the only administrator (recovery: wait, or an administrator resets the password). Password hashing runs outside database transactions, so a flood of login attempts costs CPU but does not hold database connections.
- D16 Per-request check (approved): every request with a valid token loads the user by ID (one query by primary key) and takes the roles from the database, not from the token. A deactivated user, or a token issued before the user's `tokens_valid_from`, gets 401. Role changes and deactivation therefore apply immediately. A password change, a password reset and deactivation set `tokens_valid_from` (added to migration 006 after the Step 6 review, approved 2026-12-19), which invalidates all of the user's earlier access and refresh tokens for good: reactivating a user does not bring earlier logins back. Access tokens carry whole seconds, so a token issued in the same second as the change stays valid until it expires (at most 15 minutes).
- D17 Errors and annotations: invalid, expired or missing tokens get the existing 401 problem response (the resource server's own entry point is replaced by `SecurityProblemHandler`). Anonymous callers keep getting 401, not 403, because the filter chain requires authentication before method security runs (SEC-04). Public endpoints are marked with `@PublicEndpoint` and endpoints for any logged-in user with `@Authenticated`, so `SecurityConfigTests` still requires an explicit authorization on every endpoint.
- D18 Logging: successful and failed logins, lockouts, refresh-token reuse and administrative changes are logged with user ID or email, never passwords or tokens. A proper audit log is Phase 10.
- D19 Later: SSO can replace the password login without changing roles or authorization checks (an `external_id` column and a different login step). `CLAUDE.md` still says "Plan for OIDC/SSO"; the developer decides whether to update it.

| ID | Title | Priority | Status | Dependencies | Notes |
|---|---|---|---|---|---|
| SEC-01 | Spring Security deny-by-default baseline and problem responses | Critical | 🟢 Done | none | `SecurityConfig`, `SecurityProblemHandler`, `AnyApplicationRole`, `TechnicalAdminOnly`. Tests: `SecurityConfigTests`, `SecurityProblemHandlerTests`. |
| SEC-02 | Authentication approach and design decisions D1-D19 | Critical | 🟢 Done | none | Approach decided 2026-12-18 (own accounts, JWT access token and refresh token, multiple roles). D1-D19 approved 2026-12-18. |
| SEC-03 | Migration 005 (`app_user`, `app_user_role`), `ApplicationRole` enum, entity, repository | Critical | 🟢 Done | SEC-02 | Step 5. The `UserAccountLookup` contract moves to Step 6, its first user. |
| SEC-06 | User administration API: list, get, create, update, activate and deactivate, password reset (D8) | High | 🟢 Done | SEC-03 | Step 5. |
| SEC-07 | Role assignment (`PUT /users/{id}/roles`) and the last-administrator rule (D7) | High | 🟢 Done | SEC-06 | Step 5. |
| SEC-10 | First administrator from environment variables (D6) | High | 🟢 Done | SEC-03 | Step 5. |
| SEC-05 | Migration 006 (`refresh_token`), JWT issuing and checking, login, refresh with rotation, logout, stateless configuration without CSRF, `GET /me`, `PUT /me/password` (D9-D14, D17) | Critical | 🟢 Done | Step 5 | Step 6 (`14b87bb`). |
| SEC-11 | Lockout after failed logins, per-request account check, refresh-token revocation and cleanup (D13, D15, D16) | High | 🟢 Done | SEC-05 | Step 6 (`14b87bb`). Deactivation and password changes set `tokens_valid_from`. |
| SEC-04 | Anonymous callers get 401, not 403 (D14) | High | 🟢 Done | SEC-05 | Step 6 (`14b87bb`). `TokenAuthenticationTests` sends 9 kinds of missing or invalid token to every protected endpoint. |
| SEC-12 | Tests: persistence (every constraint), user API with the role matrix, last-administrator concurrency, login (success, failures, lockout), tokens (expired, wrong signature, no roles with a temporary password), refresh (rotation, reuse detection, grace period, expiry), access ending on deactivation and password change, migration rollback | Critical | 🟢 Done | SEC-03 | Steps 5 (`4b4e4b5`) and 6 (`14b87bb`). |
| SEC-08 | User management screens | Medium | ⚪ Deferred | SEC-07, FRN-02 | Part of the frontend. |
| SEC-09 | Authorization test matrix for all roles on all implemented endpoints | High | 🟡 Planned | SEC-05 | Grows with each module. Partly met: the seniority, competency, engineering role and question API tests check every application role on every endpoint with mock users. Still open: the same matrix with real tokens (Step 6 tests use real tokens for the login flows and for rejecting invalid tokens on every endpoint). |

### SEN – Seniority levels (Phase 3)

| ID | Title | Priority | Status | Evidence |
|---|---|---|---|---|
| SEN-01 | Migration 001 `seniority_level` table | Critical | 🟢 Done | `001-create-seniority-level-table.yaml`. Never modify it. |
| SEN-02 | Entity, repository, service, DTOs | Critical | 🟢 Done | `seniority/SeniorityLevel*`, `Create/UpdateSeniorityLevelRequest`. |
| SEN-03 | REST API (list, get, create, PUT, PATCH status) with validation and role rules | Critical | 🟢 Done | `SeniorityLevelController`. Tests: `SeniorityLevelApiTests` (30 test methods). |
| SEN-04 | Persistence and concurrency tests (optimistic locking) | High | 🟢 Done | `SeniorityLevelPersistenceTests`, `SeniorityLevelConcurrencyTests`, `SeniorityLevelServiceTests`. |
| SEN-05 | Public `SeniorityLevelLookup` contract for engineeringrole | High | 🟢 Done | `SeniorityLevelLookup`, `SeniorityLevelReference`, `SeniorityLevelLookupService` (ROL-01). |
| SEN-06 | Seniority screens | Medium | 🟢 Done | List (FRN-02, `2b6a587`); details, create, edit and status (FRN-03 Step 8, `69f9f4c`). |

### COM – Competencies (Phase 3, Step 2)

Status: COM-01 to COM-05 Done (Step 2, approved on 2026-12-18). "Expected proficiency by seniority" on competencies is deferred by decision; role-level `expectedScore` (Step 3) covers expected proficiency for now. Decisions: `CompetencyCategory` is a fixed Java enum (BACKEND, FRONTEND, DATA, ARCHITECTURE, CLOUD_DEVOPS, SECURITY, QUALITY, LEADERSHIP, SOFT_SKILLS) with no category table. Lists are readable by HR, INTERVIEWER, TECHNICAL_ADMIN and HIRING_MANAGER. Writes and the details endpoint (which includes evaluation criteria) are TECHNICAL_ADMIN only.

| ID | Title | Priority | Status | Dependencies | Acceptance criteria |
|---|---|---|---|---|---|
| COM-01 | Migration 002 `competency` table | Critical | 🟢 Done | SEN-01 pattern | Fields per `database-design.md` 5.3. Names unique among active competencies, ignoring case (approved 2026-12-18); limits: name 100, description 2000, evaluation criteria 4000 (required). Liquibase applies cleanly. Hibernate validation passes. |
| COM-02 | `CompetencyCategory` enum, entity, repository | Critical | 🟢 Done | COM-01 | Category persisted as a string. Optimistic locking `version`. |
| COM-03 | Competency service: create, update (PUT), status change, list with filters `category`, `active`, `search`, pagination and sort | Critical | 🟢 Done | COM-02, FND-05 | Reuses `PageQuery`, `SearchPattern`, `TextRules`. Deactivated, never deleted. Conflicts return 409. |
| COM-04 | Competency REST API and DTOs; list DTO omits evaluation criteria | Critical | 🟢 Done | COM-03 | `GET/POST/PUT/PATCH` per `api-design.md` 5.5. Details with criteria are TECHNICAL_ADMIN only. Lists readable by the four roles. Writes TECHNICAL_ADMIN only. |
| COM-05 | Competency tests: service, API, persistence, concurrency, authorization per role | Critical | 🟢 Done | COM-04 | Follows the seniority test set. Every role is tested for every endpoint. |
| COM-06 | Public `CompetencyLookup` contract for engineeringrole | High | 🟢 Done | COM-03 | `CompetencyLookup`, `CompetencyReference` (without evaluation criteria), `CompetencyLookupService` (ROL-01). `CompetencyCategory` is now public because the reference exposes it. |
| COM-07 | Competency screens | Medium | 🟢 Done | FRN-03 Step 8 | FRN-03 Step 9, commit `4406e52`. |

### ROL – Engineering roles (Phase 3, Step 3)

Status: ROL-01 to ROL-07 Done: reviewed (APPROVED WITH COMMENTS, low items fixed), approved and committed as `f2f16c9` on 2026-12-18. Migration 003 applied to the Compose database and checked live. Activating a role that still uses deactivated references is allowed (developer decision). Implementation choices: names unique among active roles, ignoring case (as for competencies); name 100, description 2000; at most 50 competencies per role; `engineering_role_competency` uses the composite key (role, competency) instead of an `id` column; display order is the list order. Decisions: migration 003; one seniority level per role; each competency at most once per role; weights are whole percentages 1-100, total never above 100 and exactly 100 for an active role; new roles start inactive; `minimumScore` is optional and only for mandatory competencies; `expectedScore` is optional and at least `minimumScore`; both scores are 1-5; default duration 15-480 minutes; replacing the competency set checks and increments the role version in the same transaction; inactive competencies or levels cannot be newly selected, but existing uses continue and are flagged; `GET /engineering-roles/{id}/competencies` is dropped (details include competencies).

| ID | Title | Priority | Status | Dependencies |
|---|---|---|---|---|
| ROL-01 | `SeniorityLevelLookup` and `CompetencyLookup` public contracts | Critical | 🟢 Done | SEN-02, COM-03 |
| ROL-02 | Migration 003 `engineering_role` and `engineering_role_competency` (unique role+competency, FKs, indexes, check constraints) | Critical | 🟢 Done | COM-01, SEN-01 |
| ROL-03 | Entities and repositories | Critical | 🟢 Done | ROL-02 |
| ROL-04 | Role service: create (inactive), update, status change, activation rule (weights total 100) | Critical | 🟢 Done | ROL-01, ROL-03 |
| ROL-05 | Competency set replacement (`PUT /engineering-roles/{id}/competencies`) with version check and increment, weight and score validation, inactive-reference rule and flagging | Critical | 🟢 Done | ROL-04 |
| ROL-06 | Role REST API, DTOs, role-based access | Critical | 🟢 Done | ROL-05 |
| ROL-07 | Role tests: weights (boundaries, over 100, activation), scores, duplicates, version conflicts, inactive references, authorization | Critical | 🟢 Done | ROL-06 |
| ROL-08 | Role and competency screens (frontend) | Medium | 🟢 Done | FRN-03 Step 10, commit `8d0c55e` |

### QBK – Question bank (Phase 4)

Status: decisions D1-D12 approved by the developer on 2026-12-18. QBK-02 to QBK-07 implemented on 2026-12-18 as Step 4 (commits `16954f6` and `a63c742`), reviewed (approved with comments; the low items are fixed) and approved; 349 of 349 tests passing. Migration 004 applied to the Compose database. Package `questionbank`, migration 004. Access per `api-design.md` §8: TECHNICAL_ADMIN only ("No default access" for HR and HIRING_MANAGER; interviewers see questions only through assigned interviews in Phase 7). Approved decisions:

- D1 Versioning: `question` holds metadata; `question_version` holds immutable content. The current version is `question.current_version_number` (unique `(question_id, version_number)`), instead of a `current_version_id` foreign key that would make the two tables reference each other.
- D2 Versioned content: question text, expected answer, rubric, practical scenario, follow-up questions. Metadata (editable, not versioned): title, competency, type, difficulty, estimated duration, seniority levels, tags. Interviews will snapshot both, so later edits never change history.
- D3 Endpoints: `POST /questions` creates the question in DRAFT with version 1. `PUT /questions/{id}` changes metadata only. `POST /questions/{id}/versions` adds a content version; it requires the question's `version` and increments it. Every content change creates a version, also in DRAFT. Versions are never edited or deleted.
- D4 Status: DRAFT→ACTIVE, DRAFT→ARCHIVED, ACTIVE→ARCHIVED, ARCHIVED→ACTIVE; no return to DRAFT. ARCHIVED questions are read-only (409 on PUT and new versions). Never deleted. Only ACTIVE questions can be newly selected in templates (Phase 5).
- D5 Rubric: structured, one required description per score 1-5, matching the evaluation scale.
- D6 Tags: `question_tag` table; lowercase words and hyphens (for example `java-memory-model`), at most 50 characters and 10 tags; the service normalizes case; exact-match filter.
- D7 Seniority applicability: `question_seniority_level` join table, at least one level. Filter `seniorityLevelId` (an ID, as for engineering roles; a UUID until Step 15, a number since) instead of `seniority=SENIOR`.
- D8 Enums: `QuestionType` THEORETICAL, CODING, SYSTEM_DESIGN, ARCHITECTURE_DECISION, BEHAVIORAL_LEADERSHIP; `QuestionDifficulty` BASIC, INTERMEDIATE, ADVANCED, EXPERT; `QuestionStatus` DRAFT, ACTIVE, ARCHIVED. Database checks mirror them.
- D9 Limits: title 200; question text 4000 (required); expected answer 8000 (required); practical scenario 4000 (optional); each rubric level 1000 (required); at most 10 follow-ups of 1000; estimated duration 1-120 minutes (required). Titles are not unique.
- D10 Access: TECHNICAL_ADMIN only on every endpoint. The list never contains version content.
- D11 Inactive references: as for engineering roles. Inactive competencies and levels cannot be newly selected; existing uses remain, are flagged, and do not block activation.
- D12 Deferred: `created_by` (needs users, SEC-06), the engineering role filter and a public `QuestionLookup` (Phase 5, their first consumer), an approval workflow for question changes (open question in `requirements.md`).

| ID | Title | Priority | Status | Dependencies |
|---|---|---|---|---|
| QBK-01 | Phase 4 design decisions (versioning, status workflow, rubric, tags, seniority applicability, limits) | Critical | 🟢 Done | COM-03, SEN-05 |
| QBK-02 | Migration 004: `question`, `question_version`, `question_seniority_level`, `question_tag`, `question_version_follow_up` with FKs, checks and indexes | Critical | 🟢 Done | QBK-01 |
| QBK-03 | Enums (`QuestionType`, `QuestionDifficulty`, `QuestionStatus`), entities and repositories | Critical | 🟢 Done | QBK-02 |
| QBK-04 | Question service: create (DRAFT with version 1), update metadata, status transitions, list with filters and pagination (no N+1) | Critical | 🟢 Done | QBK-03 |
| QBK-05 | Content versions: create a version (version check, number increment), list versions, get a version | Critical | 🟢 Done | QBK-04 |
| QBK-06 | REST API and DTOs per `api-design.md` §5.6; list omits expected answers and rubrics | Critical | 🟢 Done | QBK-05 |
| QBK-07 | Tests: service, API with the per-role matrix, persistence (every constraint), concurrency (two versions on the same question version), migration rollback | Critical | 🟢 Done | QBK-06 |
| QBK-08 | Question bank screens | Medium | 🟢 Done | FRN-04 Steps 11 (`b0ebba0`) and 12 (`53bc1de`). |

### TPL – Interview templates (Phase 5)

Status: planned on 2026-12-20; decisions D1-D9 approved by the developer on 2026-12-20 ("approve all as recommended"). TPL-01 to TPL-08 done as Step 19, commit `6531858`, reviewed (APPROVED WITH COMMENTS, items fixed before the commit). TPL-09 to TPL-11 done as Steps 20-22; the chapter is complete (2026-12-21).

- D1 Versioning: no template version tables and no `/versions` or `/publish` endpoints. Interviews (INT) keep their own copy of the template, questions, expected answers, rubrics, weights and thresholds, and record the template's `version`; activation takes the place of publishing. Old template revisions are visible only through the interviews that used them.
- D2 Role: one engineering role per template, required. The seniority is the role's (not stored twice). The duration defaults to the role's default duration. The role of a draft or active template can be changed to another active role; the competencies and questions stay as they are (kept on review, 2026-12-20: interviews keep their own copy, so a role change never affects them).
- D3 Competencies: the template's own set, copied from the role's active competencies at creation (weight, mandatory, minimum score; the role's expected score is not used), then edited freely. Rules as for roles: weights 1-100, total at most 100 and exactly 100 to activate; minimum score 1-5 only for mandatory competencies; each competency once; at most 50; inactive competencies cannot be newly added, existing ones are flagged.
- D4 Questions: an ordered list, each question once, at most 50, with optional allocated minutes (1-120; the total against the duration is shown, not enforced). Each records the exact question version current when it was added. Only active questions of one of the template's competencies can be added. A newer version is flagged (`newerVersionAvailable`) and taken only on request (`questionVersionId` naming the current version). Archived questions stay, are flagged and do not block activation.
- D5 Status: DRAFT → ACTIVE or ARCHIVED; ACTIVE → ARCHIVED; ARCHIVED → ACTIVE; never back to DRAFT, never deleted. Draft and active templates are editable; archived ones are read-only. Activation requires an active role, weights totalling 100, at least one question, a question for every competency and every question in one of the competencies; an active template must keep meeting the content rules.
- D6 Access: technical administrators only. Details never contain the questions' content. HR read access to active templates is added with INT, its first use.
- D7 Endpoints: list (filters role, seniority level, status, name search), details, `POST`, `PUT`, `PUT /competencies`, `PUT /questions` (each checks and increments the version), `PATCH /status`. See `api-design.md` §5.7.
- D8 Limits: name 100, unique among templates that are not archived, ignoring case; description 2000; duration 15-480 minutes.
- D9 Deferred: `created_by` (SEC-06), an approval workflow for template changes (open question in `requirements.md`), HR read access (D6).

| ID | Title | Priority | Status | Dependencies |
|---|---|---|---|---|
| TPL-01 | Phase 5 design decisions D1-D9 | Critical | 🟢 Done | QBK, ROL |
| TPL-02 | Public lookups `EngineeringRoleLookup` and `QuestionLookup` (no N+1) | Critical | 🟢 Done (Step 19, `6531858`) | ROL, QBK |
| TPL-03 | Migration 009: `interview_template`, `interview_template_competency`, `interview_template_question` with FKs, checks and indexes | Critical | 🟢 Done (Step 19, `6531858`) | TPL-01 |
| TPL-04 | Entities and repositories | Critical | 🟢 Done (Step 19, `6531858`) | TPL-03 |
| TPL-05 | Service: create (copied from the role), update, status and activation rules, list with filters | Critical | 🟢 Done (Step 19, `6531858`) | TPL-02, TPL-04 |
| TPL-06 | Competency set and question list replacement (version check, order, rules, flags, update to the newest version) | Critical | 🟢 Done (Step 19, `6531858`) | TPL-05 |
| TPL-07 | REST API and DTOs; `api-design.md` §5.7 | Critical | 🟢 Done (Step 19, `6531858`) | TPL-06 |
| TPL-08 | Tests: service, API with the per-role matrix, persistence, concurrency, rollback | Critical | 🟢 Done (Step 19, `6531858`) | TPL-07 |
| TPL-09 | Development seed (migration 010, local only): the three example templates of `requirements.md` | Medium | 🟢 Done (Step 20, `806b02d`) | TPL-08 |
| TPL-10 | Template screens: list, details, create, edit, status | Medium | 🟢 Done (Step 21, `2ab26a6`) | TPL-07 |
| TPL-11 | Template editors: competency set and question picker filtered to the template's competencies, with ordering | Medium | 🟢 Done (Step 22, `4cc0f0e`) | TPL-10 |

### CAN – Candidates (Phase 6)

Status: planned on 2026-12-21; decisions C1-C9 approved by the developer on 2026-12-21 ("approve all as recommended"). Done with Steps 23-26 (`2e72ce6`, `55b45be`, `9e98694`, `6de5dac`); only CAN-D (deletion and retention, Q-09) remains, deferred.

- C1 Data model: `candidate` (the person) and `candidate_application` (one recruitment process: engineering role, recruitment reference, applied-on date, status). A person who applies again or for two roles stays one candidate; interviews will refer to an application.
- C2 Fields (answers the open question on mandatory candidate information in `requirements.md` §9): required full name (one field, 200) and email (254, ASCII, stored in lowercase, unique among candidates); optional phone (40, digits, spaces and `+ ( ) . / -`), profile reference (500, a link or document reference; no file uploads while CV storage is undecided) and internal notes (4000).
- C3 Application status: NEW → IN_PROCESS, ON_HOLD, REJECTED, WITHDRAWN; IN_PROCESS → ON_HOLD, HIRED, REJECTED, WITHDRAWN; ON_HOLD → IN_PROCESS, REJECTED, WITHDRAWN. HIRED, REJECTED and WITHDRAWN are final; a new attempt is a new application. At most one open application per candidate and role (database index). Set by HR by hand: the system never decides a hiring outcome. The candidate has no status of its own (replaces `PATCH /candidates/{id}/status` of the early API draft).
- C4 Access: HR only (`@HrOnly`), also for users with HR among other roles. Hiring managers (read) and interviewers (their candidates) get access with INT and RPT, when it can be tied to interviews. Technical administrators: none, as in `api-design.md` §8. Navigation: "Candidates" for HR only.
- C5 Personal data: internal notes only in the details; the list carries name, email and the applications' roles and statuses; search by name or email. No personal data in messages or logs: a duplicate email is refused without the address, request objects leave personal data out of `toString`. No deletion or anonymisation in this chapter (CAN-D), retention period open (Q-09).
- C6 Endpoints: list (search, `engineeringRoleId`, `applicationStatus`; sort `fullName`, `email`, `createdAt`, `updatedAt`), details, `POST`, `PUT`; applications: `POST`, `PUT` (reference, date, role only while NEW), `PATCH /status`. Every application change checks and increments the candidate's version. Applications need an active role (`EngineeringRoleLookup`). See `api-design.md` §5.8.
- C7 Deferred: `created_by` (with AUD, for every table alike), interview history (INT), hiring manager and interviewer access (INT, RPT), deletion and retention (CAN-D, Q-09), comparing candidates (RPT).
- C8 Development seed: changeset 012 (context `seed`), five made-up candidates with `@example.com` emails and applications in several statuses.
- C9 HR access for the developer's browser checks: the HR role is added once to the local administrator through `PUT /api/v1/users/{id}/roles` (Swagger UI, local profile); no change to the administrator bootstrap, user screens (SEC-08) stay deferred.

| ID | Title | Priority | Status | Dependencies |
|---|---|---|---|---|
| CAN-01 | Phase 6 design decisions C1-C9 | Critical | 🟢 Done | ROL, SEC |
| CAN-02 | Migration 011: `candidate`, `candidate_application` with FKs, checks, unique email and the open-application index | Critical | 🟢 Done (Step 23, `2e72ce6`) | CAN-01 |
| CAN-03 | `@HrOnly`, entities, repository, service (C2, C3, C6), list filters without N+1 | Critical | 🟢 Done (Step 23, `2e72ce6`) | CAN-02 |
| CAN-04 | REST API and DTOs; `api-design.md` §5.8, `database-design.md` §8 | Critical | 🟢 Done (Step 23, `2e72ce6`) | CAN-03 |
| CAN-05 | Tests: API with the per-role matrix, persistence, concurrency, OpenAPI, status transitions, rollback | Critical | 🟢 Done (Step 23, `2e72ce6`) | CAN-04 |
| CAN-06 | Development seed (changeset 012, local only): five candidates, seven applications, every status and role | Medium | 🟢 Done (Step 24, `55b45be`) | CAN-05 |
| CAN-07 | Candidate screens: list, details, create, edit; navigation for HR. The profile reference is shown as a link only when it starts with `http://` or `https://` (never a `javascript:` or other link; review of Step 23) | Medium | 🟢 Done (Step 25, `9e98694`) | CAN-04 |
| CAN-08 | Application screens: add, edit, change status on the candidate details page | Medium | 🟢 Done (Step 26, `6de5dac`) | CAN-07 |
| CAN-D | Deletion or anonymisation of candidates once the retention period is decided (Q-09) | High | ⚪ Deferred | Q-09 |
| AUD-01 | Keep personal data out of logs when the database refuses a write: log only the SQL state and the constraint name for integrity violations (`ApiExceptionHandler`), and keep Hibernate's SQL warning from logging key values (review of Step 23) | High | ⚪ Deferred (AUD) | CAN-05 |
| AUD-02 | Log interviewers' reads of expected answers and rubrics (`GET /interviews/{id}/workspace`): who, which interview, when; without the content (review of Step 28) | Medium | ⚪ Deferred (AUD) | INT-07 |

### INT – Interviews (Phase 7)

Status: planned on 2026-12-21; decisions I1-I10 approved by the developer on 2026-12-21 ("implement step 27 as planned"). The developer checked Steps 25 and 26 in the browser with HR first (all fine). INT-01 to INT-06 done: Step 27, commit `c0b7bdc`, committed by the developer on 2026-12-22 and checked live. Decisions I11-I18 approved by the developer on 2026-12-22 ("approve all as recommended, implement step 28"); INT-07 done: Step 28, commit `c61f8e9`, committed by the developer on 2026-12-22 and checked live. Decisions I19-I24 approved by the developer on 2026-12-22 ("approve all as recommended, implement step 29"); INT-08 done: Step 29, commit `23e343d`, committed by the developer on 2026-12-22 and checked in the developer's database. Decisions I25-I33 (planned as H1-H9) approved by the developer on 2026-12-22 ("approve all as recommended, implement step 30"), with INT-09 split as recommended: Step 30 the list, details and status changes (INT-09), Step 31 the forms (INT-11), Step 32 the interviewer screens (INT-10). INT-09 done: Step 30, commit `2ac2763`, committed by the developer on 2026-12-22 and checked live. Decisions I34-I42 (planned as K1-K9) approved by the developer on 2026-12-22 ("approve all as recommended, implement step 31"); INT-11 done: Step 31, commit `5ed3eea`, committed by the developer on 2026-12-22 and checked live. Decisions I43-I51 (planned as L1-L9) approved by the developer on 2026-12-22 ("approve all as recommended, implement step 32"); INT-10 done: Step 32, commit `d924c47`, committed by the developer on 2026-12-22 and checked live. Every INT ticket is done; Phase 7 is complete.

- I1 Data model: an interview belongs to a candidate's application (C1); tables `interview`, `interview_interviewer`, `interview_competency`, `interview_question`, `interview_question_follow_up` (migration 013). The interview keeps the template's ID, name and `version` at creation. Added during implementation: the interview also stores the candidate (a composite foreign key ensures the application is the candidate's) and the engineering role (the template's role, so a later role change of a NEW application does not change it). An application can have several interviews, also from the same template (needed after a cancellation; review of Step 27).
- I2 Application and template: the application must be NEW or IN_PROCESS (on hold or closed: 409); the template must be ACTIVE and for the application's role (400). Creating an interview never changes the application's status. Closing an application does not touch its interviews; HR cancels them by hand. Added during implementation: scheduling and starting an interview also need the application to be NEW or IN_PROCESS. Rescheduling and changing the interviewers of a scheduled interview do not, so HR can keep arranging it while the application is on hold (review of Step 27, kept as is and tested).
- I3 Snapshots: taken in the creating transaction and never changed, also for drafts; to use a newer template HR cancels and creates a new interview. Competencies: ID, name and category at creation, weight, mandatory, minimum score, order. Questions: the exact version the template names (not the newest), with the question's title, type, difficulty and estimated minutes at creation, the text, expected answer, five rubric levels, practical scenario, follow-ups, allocated minutes and order. Archived questions of the template are copied. New lookups: `QuestionContentLookup` (separate from `QuestionLookup`, which never gives the content), `InterviewTemplateLookup`, and `CandidateLookup`. The application's candidate and the template are locked for share while the interview is created. A template whose question has moved out of its competencies is refused (409) until it is updated.
- I4 Status: DRAFT → SCHEDULED or CANCELLED; SCHEDULED → IN_PROGRESS or CANCELLED; IN_PROGRESS → COMPLETED or CANCELLED; COMPLETED and CANCELLED final. New interviews are drafts. Scheduling needs a time in the future and at least one interviewer, all available. Only drafts and scheduled interviews can be edited. HR sets every status in Phase 7; Phase 8 decides whether submitted evaluations complete an interview.
- I5 Scheduling: `scheduledAt` is an instant (ISO-8601 with offset, `timestamptz`), optional for drafts, required when scheduled, in the future whenever set or changed (an unchanged time may have passed). Rescheduling is an edit. Duration from the template, 15-480. No calendar clash checks or notifications.
- I6 Interviewers: at most 5 (0 allowed in a draft), each once, active users with the INTERVIEWER role (including HR users who also hold it). Users who become unavailable stay assigned and are flagged (`available: false`); HR replaces them. Users who stay keep their assignment time. HR picks from `GET /interviews/interviewer-options` (`UserAccountLookup.findActiveWithRole`); the user endpoints stay technical-admin only.
- I7 Access: HR only (`@HrOnly`). HR's views show competencies and question titles, type, difficulty and minutes, never question texts, expected answers or rubrics (`requirements.md` §3.1). HR's read access to templates (TPL D6) is `GET /interviews/template-options?applicationId=` (ID, name, duration, version). Interviewers in Step 28; hiring managers with RPT; technical administrators none.
- I8 Endpoints (`api-design.md` §5.9): list (filters `status`, `candidateId`, `interviewerUserId`, `from`/`to`; sort `scheduledAt`, `createdAt`, `updatedAt`), details, `POST`, `PUT`, `PUT /interviewers`, `PATCH /status`; every change checks and increments the version. Changed during implementation: no search by candidate name, because the names are in the candidate module and a cross-module query would break the module boundary; HR filters by `candidateId` from the candidate's page. Interviews without a time come last in both sort directions (review of Step 27).
- I9 Integrity (`database-design.md` §9): unique (interview, user); foreign keys from the copies to the original question, version and competency; each copied question in one of the interview's competencies (a deferred foreign key); indexes on the candidate, application, role, template, time, status and interviewer.
- I10 Deferred: `created_by` and `assigned_by` (AUD), accepting or declining an assignment, notifications and calendar checks, hiring manager access (RPT), status changes driven by evaluations and an evaluation status (EVA).
- I11 Interviewer access (Step 28): `@InterviewerOnly` (INTERVIEWER role) on both endpoints, and the service checks that the caller is assigned. Without the role: 403 (HR, technical administrators, hiring managers). Not assigned, unknown or not visible: 404, so that guessed IDs reveal nothing. Removing an interviewer ends their access at once. A user with HR and INTERVIEWER keeps HR's views and sees here only their own assignments.
- I12 Visible statuses: SCHEDULED, IN_PROGRESS and COMPLETED (completed kept for Phase 8). Drafts (HR is still arranging them) and cancelled interviews are hidden: 404 and not listed.
- I13 `GET /interviews/assigned-to-me`: paged; optional `status` among the visible ones (others: 400); sort `scheduledAt` (default, soonest first) or `updatedAt`. Items: ID, candidate's name, role, template name, time, duration, status, interviewers' names.
- I14 Candidate data for interviewers: the full name only; no email, phone, notes or profile reference. Other interviewers by name only, without email or availability.
- I15 `GET /interviews/{id}/workspace`: the interview, the copied competencies and the copied questions in order with their full content (text, expected answer, five rubric levels, practical scenario, follow-ups, estimated and allocated minutes). Questions carry their `competencyId`; the frontend groups them. Expected answers and rubrics are shown before and during the interview (Workflow C).
- I16 Read-only: interviewers change nothing in Phase 7; starting and completing stay with HR (I4). Whether interviewers start an interview is decided in EVA.
- I17 Queries: the workspace reads the full questions through the interview's question collection, with the follow-ups in one batch; candidates, roles and users through the batch lookups. Bounded and tested (list at most 6 statements, workspace at most 8). No new index or migration.
- I18 Deferred: logging workspace views (AUD-02), the candidate's profile reference for interviewers, interviewers starting an interview, private notes and scores (EVA), hiring manager access (RPT).
- I19 Seed interviewers (Step 29): Jonas Berg and Priya Nair (active) and Sofia Marin (inactive, only on the completed interview, so HR sees the "no longer available" flag), `@example.com`, INTERVIEWER role, as `UserService` leaves them (version 0, password change required; Sofia Marin deactivated a day ago, version 1). Their password hash is a BCrypt hash of a random value that was never kept: nobody can log in as them, and Git holds no development password.
- I20 Seed interviews: five, for the open applications of Maria Jensen and Emma Clarke, from the two active Senior Developer templates: Maria Technical Screening COMPLETED 4 days ago (Sofia Marin), Maria Senior Developer SCHEDULED in 3 days (Jonas Berg, Priya Nair), Emma Technical Screening IN_PROGRESS since 30 minutes before the seed ran (Priya Nair), Emma Senior Developer DRAFT and CANCELLED (no time, no interviewers). The times are relative to when the seed runs; on a long-lived database the scheduled time passes and the interview stays in progress, which the rules allow (an unchanged time may have passed).
- I21 Seed copy: each interview copies its template's competencies (with the competency's name and category) and questions (the exact version the template names, with title, type, difficulty, estimated minutes, content and follow-ups) in SQL, as `InterviewService` does. Template name, version and duration at seed time. Row versions: 0 when created with time and interviewers, plus 1 per status change. Each interview is created a fixed number of hours before the seed runs (120, 48, 46, 24 and 12), so each at a different time; the preconditions ensure that this is after its template's last change and its application. Interviewers are assigned at creation; IDs follow the creation times. The order of competencies and questions is copied from the template, which stores it as 0, 1, 2 … like the service's list index (checked in `InterviewTemplateService` and in the developer's database; review of Step 29).
- I22 Seed lookups: rows found by email, role name, template name and status, never by ID. Skipped (marked as run) if a seeded interviewer exists, Maria Jensen or Emma Clarke already has an interview, a template is no longer active, was changed in the last 121 hours or has a question outside its competencies (which `InterviewService` would refuse), or an application is no longer open or younger than its interviews (121 hours for Maria Jensen, 47 for Emma Clarke). Added in the review of Step 29: without them, a recently edited template on a long-lived database gave impossible dates, and a question outside the competencies made the deferred foreign key fail Liquibase and the backend start. The rollback deletes every interview of the two candidates (also ones the developer created) and the three users; it fails while a seeded interviewer is assigned to another interview.
- I23 The developer's interviewer access (as C9, no code change): add INTERVIEWER to the developer's account once with `PUT /api/v1/users/{id}/roles` (Swagger UI, local profile), sending all roles (HR, TECHNICAL_ADMIN, INTERVIEWER), because the list is replaced. Until the HR screens (Step 30), add yourself to Maria Jensen's scheduled interview with `PUT /api/v1/interviews/{id}/interviewers` (the current interviewers plus yourself) and open `GET /api/v1/interviews/assigned-to-me` and the workspace; starting or completing it as HR shows the other statuses.
- I24 Seed tests (`DevelopmentSeedTests`): the five interviews with statuses, versions and interviewers; every copied competency, question and follow-up equal to the template's, competency's and question version's (both directions); the service's rules (application open, template active and of the role, template data at creation, dates, times per status, versions, ID order, interviewers); the three interviewers, their hash format and a refused login; fixed counts (24 competencies, 24 questions, follow-ups, each interview with both) so that empty templates cannot pass the comparisons; HR's list and details and the workspace through the API. `InterviewSeedPreconditionTests` rolls changeset 014 back and applies it again: run when nothing changed, skipped (MARK_RAN, nothing written) after a recent template change, a question outside the competencies, or a withdrawn application. `BackendApplicationTests` checks that without the seed context none of the seeds (007, 008, 010, 012, 014) runs.
- I25 HR screens (Step 30): a new feature `features/interview`, using only `shared`. HR-only routes `/interviews` and `/interviews/:id` (Step 31 adds `/interviews/new?applicationId=`, `/interviews/:id/edit` and `/interviews/:id/interviewers`), each its own page (F2). Navigation item "Interviews" for HR; interviewers get "My interviews" with INT-10.
- I26 From the candidate page: one "View interviews" link next to the applications opens the list filtered to the candidate (`/interviews?candidateId=`). Changed during implementation: planned as a link on each application row, but the list filters by candidate, so every row would open the same list. No interview section inside the candidate page, which would make the candidate feature depend on the interview feature. "Schedule interview" on each new or in-process application follows in Step 31.
- I27 List: time and duration, candidate (linked to the interview, with the template's name for screen readers), engineering role, template, interviewers ("no longer available" marked, "None yet") and status. Filters: status, interviewer (available ones; another one from the address shows as "Other interviewer"), from and to days in the browser's time zone, sent as instants (`to` is the start of the day after, so the end day is included); an end day before the start day is explained without asking the backend. Order: soonest or latest first; interviews without a time last in both, as the backend does. With `candidateId`, "Showing the interviews of <name>" (the name from the results, "one candidate" when there are none) and "Show every candidate". Filters, order and page in the address.
- I28 Details: status, candidate (linked to their page), engineering role, template name with its version at creation, time ("Not planned yet"), duration, interviewers with email and a "No longer available" badge, created and last changed; the copied competencies (category, weight, mandatory, minimum score) and questions (title, competency, type, difficulty, allocated and estimated minutes). No question content: the backend never sends it to HR (I7).
- I29 Status changes on the details page: only those the backend allows, as Schedule, Start, Complete and Cancel interview. Complete and Cancel are final and confirmed first. For a draft, Schedule is disabled while it lacks a time, has a time that has passed, has no interviewer or has an unavailable one, and the reasons are listed; the backend checks again, also that the application is new or in process, and its reasons are shown. The time is checked when the page renders: if it passes while the page is open, Schedule stays offered and the backend's refusal explains why (review of Step 30, kept as is). The dialogs confirm with "Complete the interview" or "Cancel the interview" and close with "Go back", because "Cancel" next to "Cancel interview" was unclear (review of Step 30; `ConfirmDialog` takes an optional `cancelLabel`, "Cancel" by default). A stale version offers "Load the latest version".
- I30 Times are instants shown in the browser's language and time zone (`DateTime`). The Step 31 forms take local times and send instants, naming the time zone.
- I31 Labels and badge tones in the feature: Draft and Cancelled neutral; Scheduled, In progress and Completed success (the warning tone is used only for "No longer available"; the text carries the meaning). Status notices name no candidate.
- I32 Tests: an in-memory backend (`interviewTestBackend.ts`) with the backend's rules for access, filters, order, versions and status changes; access, list, filters, candidate filter, days, empty and error states, details, every status change, both confirmations, a refusal, a stale version and not found.
- I33 Deferred: a calendar view, clash checks, notifications, an interview section inside the candidate page.
- I34 HR forms (Step 31), each its own page (F2), HR only: scheduling at `/candidates/:id/applications/:applicationId/interviews/new` (under the candidate, so the address names the candidate and the application; the page is in the interview feature and loads the candidate itself with `GET /candidates/{id}`, without importing the candidate feature), the time at `/interviews/:id/edit`, the interviewers at `/interviews/:id/interviewers`.
- I35 Entry points: "Schedule interview" on each new or in-process application of the candidate page (none for applications on hold or closed); "Edit time" and "Change interviewers" on the details of drafts and scheduled interviews. Changed during implementation: the reasons under a disabled Schedule name those two actions, next to them, instead of repeating them as links.
- I36 Schedule form: candidate and role shown; an application on hold, closed or not the candidate's gets an explanation and no form. Template: the active templates of the role, with their durations; none: "a technical administrator must activate one first". Time optional; duration filled in from the chosen template until typed (15-480); up to five interviewers. "Create draft" creates a draft and opens its details with a notice; Schedule there finalises it (I29).
- I37 Time: a `datetime-local` field in the browser's time zone, named in the hint, sent as an instant; empty means not planned yet (drafts only). A new or changed time must be in the future; an unchanged time is sent exactly as it was, with its seconds, so that a time that has passed but was not touched is not refused. A time skipped when the clocks go forward is refused with "This time does not exist in your time zone because the clocks change" instead of being moved an hour on; in the hour that repeats when the clocks go back, the first one is taken (review of Step 31).
- I38 Edit time: time and duration of drafts and scheduled interviews; a scheduled interview keeps a time. The template cannot change (I3). Other statuses: "Only draft and scheduled interviews can be changed."
- I39 Interviewers: checkboxes with name and email of the available interviewers; assigned ones who are no longer available are listed first, ticked and marked, until they are removed and saved. At most five; a scheduled interview keeps at least one. The same list in the schedule form. Saved as the complete list.
- I40 Form behaviour: the backend's checks repeated before sending; its field errors on the fields (`interviewerIds[1]` on the list); refusals without a field as an alert; a stale version offers the latest version and the form starts again with it (`key={version}`); Cancel asks before changes are lost ("Keep editing" or "Discard changes"), and the browser warns before reloading. Saving opens the details with a notice that names no candidate. Save waits until the interviewer options have loaded (review of Step 31). Shared within the feature: `useInterviewForm`, `FormFrame`, `TimeFields`, `InterviewerPicker`.
- I41 Tests: the Step 30 test backend gained create, update, interviewers, template options and the candidate, with the backend's rules written out (`requireAssignable`, `requireFuture`, the duration limits, editable statuses); six available interviewers, so the limit can be passed.
- I42 Deferred: recurring or bulk scheduling, a calendar beyond the browser's own picker, clash checks and notifications (I10).
- I43 Interviewer screens (Step 32) in `features/interview`, next to HR's pages: they share statuses, labels and references; their own types (`AssignedInterview`, `InterviewWorkspace`, `WorkspaceQuestion`) and API calls. The question bank's `QuestionContent` is not reused: features do not import each other, and its rubric is an object of five scores while the workspace sends a list of five.
- I44 Pages `/my-interviews` and `/my-interviews/:id` in an INTERVIEWER route group; navigation item "My interviews" for interviewers. A user with HR and INTERVIEWER sees "Interviews" and "My interviews"; HR's pages never show question content, also for an assigned interviewer.
- I45 My interviews: time and duration, candidate (linked to the workspace, with the template's name for screen readers), role, template, interviewers by name, status. Status filter Scheduled, In progress, Completed (drafts and cancelled interviews never appear, I12); soonest or latest first; filter, order and page in the address.
- I46 Workspace: candidate's name in the heading, role, template with its version at creation, time, duration, status, interviewers by name; a reminder that expected answers and rubrics are confidential; a contents list of competencies and questions linked to each question (a competency without questions says "(no questions)" rather than showing an empty list; review of Step 32); the questions grouped by competency in the competencies' order (weight, mandatory, minimum score), numbered in the interview's order; each with type, difficulty, allocated and estimated minutes, version, text, expected answer, the rubric for the scores 1 to 5, practical scenario and follow-ups ("None." when empty). Everything is shown open, to read or print. A question of an unlisted competency would be shown last, under "Other questions".
- I47 Read only: no actions; starting and completing stay with HR (I16). Completed interviews stay viewable.
- I48 Not found: an interview the user is not assigned to, a draft, a cancelled one and an unknown ID all show "This interview was not found or is not assigned to you." (the backend's 404). Its own words rather than the backend's message, which names the ID, and unlike HR's details page, so that every case reads the same. Other failures offer to try again, and the workspace is never shown next to an error (review of Step 32).
- I49 The developer's interviewer login (as I23, no seeded password): INTERVIEWER is added to the developer's account in the local database after the commit, keeping HR and TECHNICAL_ADMIN; HR then adds the developer to Maria Jensen's scheduled interview with "Change interviewers". A seeded interviewer login stays rejected (I19).
- I50 Tests: an in-memory backend for the two endpoints with the backend's rules written out (INTERVIEWER only, assigned and visible interviews only, 404 otherwise, the status values); access, both navigation items, the list's order, filter, ignored values, empty and error states, the workspace's details, grouping, numbering, contents, full content, "None." texts, no actions, not found for four cases, a retry.
- I51 Deferred: logging who opens a workspace (AUD-02), notes and scores (EVA, Phase 8), a print view, interviewers starting an interview.

| ID | Title | Priority | Status | Dependencies |
|---|---|---|---|---|
| INT-01 | Phase 7 design decisions I1-I10 | Critical | 🟢 Done | TPL, CAN, SEC |
| INT-02 | Migration 013: interview, interviewers, competency and question copies, with FKs, checks, indexes and rollback | Critical | 🟢 Done (Step 27, `c0b7bdc`) | INT-01 |
| INT-03 | Lookups: `CandidateLookup`, `InterviewTemplateLookup`, `QuestionContentLookup`, `UserAccountLookup.findAll` and `findActiveWithRole` (fixed number of queries) | Critical | 🟢 Done (Step 27, `c0b7bdc`) | INT-01 |
| INT-04 | Entities, repository, service: create with the copy in one transaction, update, interviewers, status (I2-I6) | Critical | 🟢 Done (Step 27, `c0b7bdc`) | INT-02, INT-03 |
| INT-05 | REST API and DTOs for HR, interviewer and template options; `api-design.md` §5.9, `database-design.md` §9 | Critical | 🟢 Done (Step 27, `c0b7bdc`) | INT-04 |
| INT-06 | Tests: per-role matrix, copy unchanged after template and question bank changes, nothing written on failure, locks, stale versions, bounded queries, OpenAPI; the migration's rollback through the general Liquibase rollback check | Critical | 🟢 Done (Step 27, `c0b7bdc`) | INT-05 |
| INT-07 | Interviewer backend: `GET /interviews/assigned-to-me` and `/{id}/workspace` with the full copied content, only for assigned interviewers | Critical | 🟢 Done (Step 28, `c61f8e9`) | INT-06 |
| INT-08 | Development seed (changeset 014, local only): interviews in several statuses for the seeded candidates; the developer's account gets INTERVIEWER through the API (as C9) | Medium | 🟢 Done (Step 29, `23e343d`) | INT-06 |
| INT-09 | HR screens: interview list, details and status changes; "View interviews" from the candidate page (I25-I33) | Medium | 🟢 Done (Step 30, `2ac2763`) | INT-06 |
| INT-10 | Interviewer screens: "My interviews" and the workspace (Step 32, I43-I51) | Medium | 🟢 Done (Step 32, `d924c47`) | INT-07 |
| INT-11 | HR interview forms (Step 31, I34-I42): "Schedule interview" from a new or in-process application (template, optional time, duration, up to 5 interviewers), edit time and duration, change interviewers; split from INT-09 | Medium | 🟢 Done (Step 31, `5ed3eea`) | INT-09 |

### FRN – Frontend (Phases 3-9)

Timing (agreed with the developer on 2026-12-18): the first frontend slice starts after the Phase 4 backend and the login (Steps 5 and 6), so the frontend is built against real tokens from the start. It covers the admin area (seniority levels, competencies, engineering roles, questions). From Phase 5 on, backend and frontend are built together per module.

Status: FRN-01 decisions D1-D14 approved by the developer on 2026-12-19 (recommended by the planner, checked against the code; React Router 8 confirmed by the developer). FRN-02 (Step 7) Done: reviewed (APPROVED WITH COMMENTS, items fixed) and committed as `2b6a587` on 2026-12-19. FRN-03 plan and decisions F1-F8 approved by the developer on 2026-12-19; Step 8 Done: reviewed (APPROVED WITH COMMENTS, items fixed) and committed as `69f9f4c`. Step 9 Done: reviewed (APPROVED WITH COMMENTS, items fixed) and committed as `4406e52`. Step 10 Done: reviewed (APPROVED WITH COMMENTS, items fixed) and committed as `8d0c55e`; FRN-03 is complete. FRN-04 plan approved by the developer on 2026-12-20 (decisions Q1-Q9 as recommended); Step 11 Done: reviewed (APPROVED WITH COMMENTS, items fixed) and committed as `b0ebba0`. Step 12 Done: reviewed (APPROVED WITH COMMENTS, items fixed) and committed as `53bc1de`; FRN-04 is complete. FRN-05 plan approved by the developer on 2026-12-20 (decisions T1-T7 as recommended); Step 13 implemented and reviewed (APPROVED WITH COMMENTS, items fixed), uncommitted; the two-tab browser check is pending.

Current frontend (checked 2026-12-20): React 19.3, TypeScript 7, Vite 8 (dev proxy `/api` to `http://localhost:8080`), Vitest 5 with jsdom, React Testing Library, oxlint (FND-04: `npm run lint:docker`, and CI on Node 24), React Router 8. `src/` has the FRN-02 foundation (`app/`, `shared/`, `features/auth`), the seniority level screens (`features/seniority`, Step 8), the competency screens (`features/competency`, Step 9) and the engineering role screens (`features/engineeringrole`, Step 10).

- D1 Routing: `react-router` (new dependency, approved), declarative mode (`BrowserRouter`, `Routes`, `Route`, `Outlet`, `Navigate`; `MemoryRouter` in tests), imported from the single `react-router` package. Version: the current major, 8.x (8.5.5 on 2026-12-19). The planner recommended v7, but v8 has been stable since June 2026, keeps declarative mode, and its documentation calls the upgrade from v7 non-breaking; it needs React 19.2.7+ and Node 22.22+ (both met). No data router (loaders and actions) for now.
- D2 Route guards: `RequireAuth` (sends anonymous users to `/login`, remembering the requested page), `RequireRole` (shows a 403 page) and a forced redirect to `/change-password` while `mustChangePassword` is true. Guards only shape the UI; the backend enforces access, and 401 and 403 responses are always handled.
- D3 API types: written by hand per feature (`features/<feature>/types.ts`), matching the backend DTOs; no generated types and no `openapi-fetch` for now. Revisit `openapi-typescript` (dev dependency, needs approval) when the types drift or the question bank forms start (FRN-04).
- D4 API client: a small typed wrapper over `fetch` in `shared/api` with relative URLs under `/api/v1` (one constant in `shared/config.ts`, no environment variable until a deployment needs another origin). Errors become an `ApiError` with the status and the RFC 9457 problem detail, including `errors[]`.
- D5 Tokens (backend decisions D11-D14): the access token is kept in memory only, in a module of `shared/api` (never in `localStorage`, `sessionStorage`, logs or URLs). On page load the app calls `POST /auth/refresh` (the browser sends the `HttpOnly` cookie) and shows a loading screen until it knows whether the user is logged in. A 401 from any other endpoint starts one shared refresh (concurrent 401s wait for the same one) and retries the request once; login, refresh and logout are never retried; a failed refresh logs the user out locally and shows the login page. Logout calls `POST /auth/logout` and clears the local state even if the call fails. The login and refresh responses already contain the user (`user.mustChangePassword`, roles), and `PUT /me/password` returns new tokens, so no extra call is needed after a password change. Each tab refreshes on its own (the backend's 10-second grace period covers simultaneous refreshes); logging out all tabs at once is deferred.
- D6 Current user: an `AuthProvider` (React context) holds the status (loading, anonymous, authenticated) and the current user; no state management library.
- D7 Data loading: small hooks of our own (loading, error, data, reload, abort when the component unmounts), including one for paged lists. No TanStack Query until a screen needs shared caching or invalidation across screens; that need must be shown first.
- D8 Forms: controlled components and a shared `FormField` (label, `aria-invalid`, error text linked with `aria-describedby`). Client checks only for required fields and lengths; the backend is the source of truth. `errors[]` are mapped to fields; errors without a matching field go to a summary with `role="alert"`. Updates send `version`; a 409 shows a conflict message with a reload action. No form library for now (revisit for the question form, FRN-04).
- D9 Styling: plain CSS with CSS modules (built into Vite) and CSS variables for colours, spacing and the focus ring. Semantic HTML, the native `<dialog>` for confirmations. No component library for now (revisit for complex widgets such as multi-selects).
- D10 Accessibility: visible focus, a skip link, `aria-live` for loading and error messages, focus moves to the page heading after navigation, tables with headers, password fields with `autocomplete` (`current-password`, `new-password`).
- D11 Folder structure (replaces the suggestion in `architecture.md` §7): `app/` (App, providers, routes, guards), `shared/` (`api/`, `components/`, `hooks/`, `domain/` for reference values used by several features, `styles/` for the shared page CSS, `config.ts`; as built, the layout is in `app/` and there is no `utils/` yet), `features/<feature>/` with `api.ts`, `types.ts`, hooks, `components/` and `pages/`, and tests next to the code, `test/` (setup, render helpers, fetch stubs). Feature folders are named after the backend modules (`auth`, `seniority`, `competency`, `engineeringrole`, `questionbank`, `user`). Features import from `shared` and from `auth` (current user) only, never from each other.
- D12 Testing: Vitest and React Testing Library, querying by role and label. New dev dependencies (approved): `@testing-library/user-event` (realistic typing and clicks) and `@testing-library/jest-dom` (matchers such as `toBeInTheDocument` and `toHaveAccessibleName`; 8.x supports Vitest 5). API calls are mocked by stubbing `fetch` with a small helper; MSW is reconsidered when there are several feature test suites (FRN-03).
- D13 Errors and pages: one top-level error boundary with a reload action, a 404 page and a 403 page. Server errors (5xx) and network failures show a generic message with a retry, never the raw `detail`.
- D14 Language and dates: English only, no i18n. Dates are formatted with `Intl.DateTimeFormat` in the browser's locale and time zone (the backend sends ISO-8601 timestamps); no date library.

FRN-02 plan (Step 7, frontend foundation; approved 2026-12-19, implemented):

1. Dependencies and clean-up: add `react-router` (8.x), and as dev dependencies `@testing-library/user-event` and `@testing-library/jest-dom` (registered in `src/test/setup.ts`). Remove the Vite template (`App.css`, `assets/`, template markup and test) and create the folder structure (D11).
2. `shared/api`: `http.ts` (JSON requests, `ApiError` from problem details), `problem.ts` (problem detail and field error types, `errors[]` to a field map), `pagination.ts` (`PageResponse`), the in-memory token store and the shared refresh with one retry. Unit tests: problem parsing, field mapping, the Authorization header, one refresh for several concurrent 401s, retry once, no retry for the auth endpoints, logout after a failed refresh, network errors.
3. `features/auth`: API calls (login, refresh, logout, `/me`, password change), `AuthProvider` (refresh on page load), `LoginPage`, `ChangePasswordPage` (forced and voluntary), logout. Tests: startup with and without a valid cookie, login success, the generic login error, field errors, the forced password change, logout.
4. `app/`: routes, `RequireAuth`, `RequireRole`, the layout (header with the user's name and logout, navigation that shows only the areas the user's roles can use), home page, 403 and 404 pages, error boundary. Tests: each guard, the navigation per role, the unknown route.
5. Shared UI: `LoadingState`, `ErrorState` (with retry), `EmptyState`, `Pagination`, `FormField`, the conflict message (409). Tests for each.
6. First screen, as a proof of the pattern: the seniority level list (`GET /api/v1/seniority-levels`: all roles; search, active filter, pagination; loading, error and empty states). Creating and editing levels stay in FRN-03.
7. Documentation: `architecture.md` §3 and §7 (done with this plan), the frontend README (how to run against the local backend), backlog and roadmap.

Done when `npm run build`, `npm test` and `npm run lint:docker` pass, CI passes, and a manual check against the local backend shows: login, reloading the page without being logged out, the seniority list, logout, the forced password change for a user with a temporary password, and a user without the technical administrator role not seeing administrator navigation. The manual check needs `TECHGAUGE_JWT_SECRET` and the administrator variables in `.env`.

Not in FRN-02: create and edit screens (FRN-03, FRN-04), user management screens (SEC-08), logging out all tabs at once, generated API types, MSW.

FRN-03 plan (Steps 8-10, admin screens; approved 2026-12-19, all steps Done):

Checked against the backend on 2026-12-19. The endpoints exist and need no change, except for proposal F1:
- Seniority levels: list and details for every role; create, edit (`PUT`, with `version`; the code cannot change) and status (`PATCH /status`) for TECHNICAL_ADMIN.
- Competencies: list (filters `active`, `category`, `search`) for every role; details (with evaluation criteria), create, edit and status for TECHNICAL_ADMIN only.
- Engineering roles:
  - list (filters `active`, `seniorityLevelId`, `search`) and details (with the competency set and `totalWeight`) for every role;
  - create (always inactive), edit, status and `PUT /competencies` (the whole ordered set, with `version`) for TECHNICAL_ADMIN.
  - Activation needs weights totalling exactly 100.
  - Inactive levels and competencies cannot be newly selected, but existing uses stay and are flagged `active: false`.
- Every 409 has the same shape: a stale `version`, a duplicate name or code, and an activation with weights not totalling 100 all differ only in the `detail` text.

Proposed decisions:
- F1 Telling conflicts apart (small backend change in `common`, no migration):
  - A stale version gets the problem `type` `urn:techgauge:problem:stale-version`. Other 409s keep the default type.
  - The frontend shows `ConflictMessage` with "Load the latest version" only for that type, and shows the `detail` of other 409s next to the form.
  - Alternative without a backend change: show the `detail` for every 409, always with a reload button. This is less clear for the user, and matching on the message text would be fragile.
- F2 Screens are pages with their own addresses, not dialogs: `/<area>`, `/<area>/new`, `/<area>/:id` (details) and `/<area>/:id/edit`.
  - After saving, the app goes to the details page.
  - The native `<dialog>` (D9) is used only to confirm a deactivation.
- F3 Status changes are made on the details page: "Deactivate", with a confirmation, and "Activate".
  - For a role whose weights do not total 100, "Activate" is disabled with the reason shown. The backend still checks.
- F4 Admin actions (New, Edit, the status buttons, the competency set editor) are shown only to TECHNICAL_ADMIN.
  - The routes `new` and `edit` are wrapped in `RequireRole(['TECHNICAL_ADMIN'])`, as is the competency details page, because its endpoint is admin-only.
  - For other roles, rows in the competency list do not link to details.
  - The backend remains the enforcement point.
- F5 Edit forms load the item and then render the form with `key={version}`, so "Load the latest version" resets the form to the new data.
  - Forms send the whole object as the backend expects (`PUT` replaces, and an empty description is sent as `null`).
  - Client checks only cover required fields, lengths, the code pattern and number ranges (D8). Everything else comes from the backend's `errors[]`.
- F6 The role competency editor (admin only; as built in Step 10, its own page at `/engineering-roles/:id/competencies`, linked from the read-only details, in line with F2) works on a local copy of the set and saves it with one `PUT /competencies`. Each row has:
  - the competency (name, category, "inactive" flag), weight 1-100, mandatory, minimum score 1-5 (only when mandatory) and expected score 1-5;
  - "Move up", "Move down" and "Remove" buttons; no drag and drop, no new dependency.
  - Above the rows, an "Add competency" select lists active competencies not yet in the set. It loads `GET /competencies?active=true&size=100`. A search field replaces it if there are ever more than 100; until then a notice says that only the first 100 are listed.
  - A live total ("Total weight: 85 of 100") with `aria-live`.
  - Errors with a field path such as `competencies[2].weight` are shown on the matching row.
  - The level select on the role form loads `GET /seniority-levels?active=true&size=100`. The current level stays selectable after it has been deactivated.
- F7 Shared additions:
  - `FormField` gains `textarea` and `select` variants, with the same labelling.
  - `ConfirmDialog` uses `<dialog>`: focus moves into it, Escape closes it, and focus returns to the button that opened it.
  - `isStaleVersion(error)` goes in `problem.ts`.
  - A small `useSubmit` hook (pending state and error), only if the first form shows the same code repeating. No form library (D8).
- F8 Tests keep the `fetch` stubs. MSW is not needed yet: each suite's stubs fit in a few lines, so no new dependency.
  - Unsaved-changes warnings are left out: React Router's blocker needs a data router (D1).
  - Sorting by column is left out; the lists use the backend's default order.

Steps (each one is planned, reviewed and committed on its own):
1. Step 8, seniority levels (SEN-06): F1 backend change with its test, F7 shared additions, then the seniority screens.
   - Screens: list rows link to details (all roles); details; create; edit; status with confirmation.
   - Navigation and routes for "New" and "Edit" (admin only).
   - Tests: the admin can create, edit and change the status; other roles see no admin actions; the backend's field errors and the duplicate-code 409 are shown on the form; a stale version shows the reload action and reloading resets the form; the deactivation confirmation can be cancelled.
2. Step 9, competencies (COM-07):
   - List with the category filter, for all roles; the category label map lives in `features/competency/types.ts`.
   - Details, create, edit and status (admin only).
   - The evaluation criteria appear only on admin pages.
   - Tests as in Step 8, plus: non-admin users cannot open details, and the list never shows criteria.
3. Step 10, engineering roles (ROL-08):
   - List with the level filter; details with the competency set (all roles); create and edit (admin only).
   - Status with the activation rule; the competency editor (F6) on its own page.
   - Tests: add, remove and reorder rows; the running total; the minimum score only for mandatory rows; row errors from the backend; activation disabled until the total is 100 and the backend's 409 when it differs; the flagged inactive references; a stale version.

Each step is done when `npm run build`, `npm test` and `npm run lint:docker` pass (and `gradlew clean build` for Step 8), and a manual check against the local backend as administrator and as a non-admin role confirms the screens.

Not in FRN-03: the question bank screens (FRN-04), user management screens (SEC-08), sorting by column, unsaved-changes warnings, generated API types, MSW.

FRN-04 plan (Steps 11 and 12, question bank screens; approved 2026-12-20, all steps Done):

Checked against the backend on 2026-12-20 (`questionbank`, `api-design.md` §5.6). No backend change is needed:
- Every endpoint is for TECHNICAL_ADMIN only, because questions contain expected answers and rubrics. The list (`GET /questions`) has no content.
- Filters: `competencyId`, `seniorityLevelId`, `type`, `difficulty`, `status`, `tag` (exact, ignoring case) and `search` (title). Default sort by title.
- `POST /questions` creates a DRAFT with content version 1.
- `PUT /questions/{id}` replaces the metadata (title up to 200, competency, type, difficulty, duration 1-120, 1-20 seniority levels, up to 10 tags), with `version`.
- `POST /questions/{id}/versions` adds a content version and returns the question.
  - Content: question text up to 4000 (required), expected answer up to 8000 (required), rubric `score1`-`score5` up to 1000 each (all required), practical scenario up to 4000 (optional), up to 10 follow-up questions up to 1000.
  - It needs the question's `version`, not the content version number.
- `PATCH /questions/{id}/status` takes `{status, version}`.
  - Allowed transitions: DRAFT to ACTIVE or ARCHIVED, ACTIVE to ARCHIVED, ARCHIVED to ACTIVE. Others return 409.
  - Archived questions are read-only (409 on `PUT` and new versions).
- `GET /questions/{id}/versions` (paged, by number, without content) and `GET /questions/{id}/versions/{versionId}` (full content).
- Inactive competencies and levels cannot be newly selected; existing uses stay and are flagged.
- Field errors use paths such as `content.rubric.score3`, `content.followUpQuestions[2]`, `seniorityLevelIds[1]` and `tags[4]`.

Proposed decisions (the questions left open for FRN-04 in D3, D8 and F8 included):
- Q1 Forms: still no form library (D8).
  - The question forms are the largest so far, but they are plain fields, a checkbox group, a text list and one fixed group of five rubric fields.
  - The patterns of FRN-03 cover them, so no new dependency is needed.
  - The content fields are one component (`QuestionContentFields`) used by "new question" and "new version".
- Q2 API types: still written by hand (D3); no `openapi-typescript`.
  - No drift has appeared in four features, and the question types are about 60 lines.
  - Revisit if a backend change breaks a screen unnoticed, or with the interview screens.
- Q3 Unsaved changes, for the question forms only (long texts, up to 8000 characters):
  - A `beforeunload` warning while a form has changes; this covers reloading and closing the tab.
  - Cancel asks for confirmation with `ConfirmDialog` when there are changes.
  - Links in the navigation are not blocked: React Router's blocker needs a data router, which D1 does not use. Moving to a data router is a separate decision if this proves insufficient.
- Q4 Seniority levels: a checkbox group (`fieldset` with `legend`) of the active levels, plus the question's own inactive ones, marked. No multi-select widget, no component library (D9).
- Q5 Tags: one text field with tags separated by commas or spaces. The client splits, trims, lowercases and removes duplicates, and checks the pattern, the length and the count. Server errors for `tags[i]` are shown on the field.
- Q6 Follow-up questions: a list with Add, Remove, Move up and Move down, using the focus and announcement handling of the role competency editor.
- Q7 Status: one action per allowed transition on the details page.
  - DRAFT: "Activate" and "Archive". ACTIVE: "Archive". ARCHIVED: "Reactivate".
  - Archiving asks for confirmation.
  - While archived, "Edit details" and "New version" are hidden, with a note to reactivate first.
  - `useStatusChange` is generalized from `active: boolean` to a target value, so that questions can reuse it.
- Q8 Field errors with indexes and nested paths:
  - `fieldErrors` in `shared/api/problem.ts` gains an optional mapping from a path to a form field, for example `tags[4]` to `tags` and `content.rubric.score3` to `rubric.score3`.
  - Follow-up errors (`content.followUpQuestions[i]`) go to their row.
- Q9 Dates: the details and the version history are the first screens with dates. A small `shared/format/date.ts` uses `Intl.DateTimeFormat` with the browser's locale and time zone (D14).

Steps (each one is planned, reviewed and committed on its own):
1. Step 11, questions:
   - Navigation item "Question bank", the first one for TECHNICAL_ADMIN only. All question routes are behind `RequireRole(['TECHNICAL_ADMIN'])`.
   - List:
     - Filters for search, competency, seniority level, type, difficulty, status and tag, all in the address.
     - Columns: title, competency, type, difficulty, levels, tags, status, current version.
     - Competency and level filters list all items, inactive ones included, at most 100 each with a notice beyond that.
   - Details (metadata, current content with the rubric as a table of scores 1-5, follow-ups, created and changed dates) and the status actions (Q7).
   - Create: metadata and content in one form; it creates a DRAFT with version 1.
   - Edit details: metadata only.
   - Shared: Q3, Q8, Q9 and the `useStatusChange` change (Q7).
   - Tests:
     - Administrators only (no navigation item and the no-access page for other roles, with no request).
     - Filters in the address.
     - Create with every field, and the client checks (required fields, limits, at least one level, tags).
     - Server errors on nested and indexed fields.
     - Each status transition, the archive confirmation and the archived question being read-only.
     - Inactive references flagged and kept.
     - A stale version.
     - The unsaved-changes confirmation.
2. Step 12, content versions:
   - "New version" (prefilled with the current content; the page says that saving creates version N+1 and that interviews already created keep their copy).
   - Version history: number, date, "current".
   - Read-only view of any version.
   - Tests: the prefilled form, saving with the question's `version`, a stale version, the history and an old version's content, an archived question offering no new version.

Each step is done when `npm run build`, `npm test` and `npm run lint:docker` pass, and a manual check against the local backend confirms the screens as administrator and the no-access page for another role.

Not in FRN-04: an approval workflow for question changes (D12, open in `requirements.md`), comparing versions, the engineering role filter (Phase 5), sorting by column, generated API types, MSW, a data router.

FRN-05 plan (Step 13, open tabs; approved 2026-12-20, Step 13 Done in `0270cea`; see §4 for two deviations: the event `login-ended` and the redirect for T5):

Current behaviour, checked in the code on 2026-12-20 (`features/auth/session.ts`, `shared/api/http.ts`, SEC D9-D16):
- Every tab keeps its own access token in memory. The refresh token cookie is shared by all tabs of the browser.
- Logging out in one tab revokes the refresh token family and clears the cookie. Other tabs keep working with their access token until it expires (up to 15 minutes), and only then go to the login page. This includes showing data that was loaded for that user.
- Logging in or changing the password in one tab does not reach the others. A tab on the login page stays there. A tab showing the password change keeps showing it.
- If another user logs in in a second tab, a first tab that is still logged in quietly continues as the new user at its next refresh. Data loaded for the previous user may stay on its screen until then.

Proposed decisions:
- T1 Mechanism:
  - One `BroadcastChannel` named `techgauge-auth` (built into browsers and Node; no new dependency).
  - Messages carry only an event name. They never carry tokens, user IDs or other user data, because any script of the origin can listen.
  - Where `BroadcastChannel` is missing, tabs behave as today.
  - Not `localStorage` events: nothing about the login is written to storage (SEC D11).
- T2 Events: `logged-out` and `logged-in`.
  - A tab sends `logged-out` when its user logs out, also when the server cannot be reached. It also sends it when the tab finds that the login has ended, that is, when a refresh returns 401. The cookie is shared, so the login has ended for every tab.
  - A tab sends `logged-in` after a login and after a password change.
- T3 Receiving `logged-out`: the tab ends its login at once.
  - It drops the access token and does not call the server (the login is already ended there). Refreshes that are still running are ignored (the existing generation counter).
  - It goes to the login page with "You have been logged out in another tab.", or "Your login has ended." when the login had expired.
  - As after a local logout, the next login starts on the home page, not on the page that was open, because the next user may be someone else.
  - Unsaved form changes are lost. The `beforeunload` warning does not apply, because the page is not unloaded.
- T4 Receiving `logged-in`: the tab refreshes its login once with the shared cookie (the existing single-refresh path).
  - A tab on the login page becomes logged in and goes to the home page.
  - A logged-in tab picks up changed roles and a completed password change.
  - Several tabs refreshing at once stay within the 10-second grace period (SEC D13).
- T5 A different user:
  - When a refresh returns a different user ID than the tab had, the routed content is mounted again (keyed by the user ID) and the tab goes to the home page with "You are now logged in as <name> in this tab too."
  - Nothing loaded for the previous user stays on screen.
  - This also covers a refresh at expiry, without a message from another tab.
- T6 Placement:
  - `features/auth/tabSync.ts` opens the channel, sends events and passes received ones to `session.ts`. The channel can be replaced in tests.
  - `session.ts` sends the events at its existing start and end points.
  - `app/` keys the routed content by user ID.
  - Notices for the login page use the existing navigation notice (`useNavigationNotice`).
- T7 Tests:
  - `tabSync` with a fake channel: the messages carry only the event, nothing is sent without `BroadcastChannel`, and closing stops listening.
  - Auth flow tests for both directions:
    - logged out in another tab, with the notice and the next login on the home page;
    - logged in in another tab from the login page;
    - a password change in another tab ending the password-change-only state;
    - a different user remounting and going home;
    - a refresh returning 401 sending `logged-out`;
    - a refresh started before the message being ignored.
  - A live check in a real browser with two tabs (Vite and the local backend).

Step 13 is done when `npm run build`, `npm test` and `npm run lint:docker` pass and the two-tab check confirms each case.

Not in FRN-05:
- Making the backend refuse old access tokens at logout. Access tokens stay valid until they expire; the other tabs stop using them. Shortening that would mean setting `tokens_valid_from` at logout, which would also end the user's logins on other devices, a security decision for the developer.
- Keeping unsaved form changes across a logout.
- Messages between different browsers or devices.

| ID | Title | Priority | Status | Notes |
|---|---|---|---|---|
| FRN-01 | Frontend foundation decisions (D1-D14) | High | 🟢 Done | Approved by the developer on 2026-12-19. |
| FRN-02 | Frontend foundation (Step 7): dependencies, folder structure, API client with token refresh, login, logout and password change, route guards, layout and role-based navigation, error and 404/403 pages, shared UI, seniority level list | High | 🟢 Done | FRN-01, SEC-05. Commit `2b6a587`, reviewed and approved 2026-12-19. |
| FRN-03 | Admin screens: seniority levels (create, edit, status), competencies, engineering roles (covers SEN-06, COM-07, ROL-08) | Medium | 🟢 Done | FRN-02. Plan approved (Steps 8-10, F1-F8). Steps 8 (`69f9f4c`), 9 (`4406e52`) and 10 (`8d0c55e`) Done. MSW reconsidered: not needed yet (F8). |
| FRN-04 | Question bank screens (QBK-08) | Medium | 🟢 Done | FRN-03. Plan approved (Steps 11 and 12, Q1-Q9). Steps 11 (`b0ebba0`) and 12 (`53bc1de`) Done. |
| FRN-05 | Keep open tabs in step with logins and logouts (`BroadcastChannel`, never carrying tokens) | Low | 🟢 Done | FRN-02. Plan approved (Step 13, T1-T7). Step 13 Done (`0270cea`); see §3. |
| FRN-06 | Show when the options of a list filter cannot be loaded (engineering roles, seniority levels, competencies): today the filter stays empty without a message, in the template, question and candidate lists alike (review of Step 25). The list itself still works | Low | 🔵 Ready | — |

### EVA – Evaluation and scoring (Phase 8)

Status: planned on 2026-12-22; decisions E1-E11 approved by the developer on 2026-12-22 ("approve all as recommended, implement step 33"), including the two open questions of `requirements.md` §9 (E5: submitted evaluations are final; E7: HR sees the submitted evaluations in full). Steps: 33 the interviewer's evaluation backend, 34 the HR backend with the scoring, 35 the seed, 36 the interviewer's evaluation form, 37 the HR results. EVA-01 done; EVA-02 and EVA-03 done: Step 33, commit `6b93b1e`, committed by the developer on 2026-12-22 and checked live.

- E1 Data model (migration 015): `evaluation` (interview, interviewer, status DRAFT or SUBMITTED, recommendation, general feedback, strengths, weaknesses, `submitted_at`, version, created and updated); one per interviewer and interview (unique), no interview sessions. `evaluation_score`: one row per competency of the interview with a score (1-5) or evidence entered (one text, "evidence and observations"); its foreign key points at the interview's copied competency (`interview_competency`), so scoring uses the copied weights and thresholds. Recommendation STRONG_YES, YES, MIXED, NO, STRONG_NO (`database-design.md` §10.3): a recommendation, never a hiring decision.
- E2 Who and when: only the interview's assigned interviewers; each sees and changes only their own evaluation. Started, changed and submitted while the interview is IN_PROGRESS or COMPLETED (409 while scheduled). An interview the interviewer may not see (draft, cancelled, not assigned, unknown) gives 404, as the workspace does (I12). Interviewers can only be changed before the interview starts, so no evaluation loses its interviewer; the database refuses removing an evaluated interviewer.
- E3 Draft and submit: a draft may be incomplete and is saved whole (`PUT` replaces it; omitted fields and competencies are cleared; blank texts are stored as none; saving the same content again keeps the version, review of Step 33). Submitting needs a score for every competency of the interview, a recommendation and general feedback (409 naming what is missing; the client saves first). Optional: strengths, weaknesses, evidence. Limits: general feedback 4000, strengths 2000, weaknesses 2000, evidence 2000 (multi-line text rules).
- E4 Scoring (Step 34, backend): per interviewer Σ(score × weight) ÷ Σ weights, 2 decimals, half-up (roadmap example 3.80); per competency the mean of the submitted scores shown with each interviewer's score, flagged "Interviewers disagree" when two scores differ by 2 or more; combined overall score from the competency results; mandatory thresholds checked separately for each mandatory competency with a minimum (not met when the combined score is below it; the interviewers who scored below it are listed); recommendations listed per interviewer, never combined.
- E5 After submission (decided by the developer on 2026-12-22, `requirements.md` §9): a submitted evaluation is final; interviewers cannot change it and there are no corrections in Phase 8. Corrections with an approval process and an audit trail come with AUD.
- E6 Interview status: submitting does not complete the interview (HR does, I4); completing does not need every evaluation (missing ones are shown in Step 34). A cancelled interview keeps its evaluations, which can no longer be read, changed or submitted by the interviewer (404).
- E7 Visibility (decided by the developer on 2026-12-22, `requirements.md` §9): interviewers never see each other's evaluations in Phase 8. HR (Step 34) sees who has submitted and who has not, the submitted evaluations in full and the calculated results, never drafts. Hiring managers with reporting (Phase 9).
- E8 Endpoints (`api-design.md` §5.11), INTERVIEWER only: `POST /interviews/{interviewId}/evaluations` (start, 201; a second one 409), `GET /interviews/{interviewId}/evaluations/mine` (204 when not started), `GET /evaluations/{id}`, `PUT /evaluations/{id}` (save a draft with the version), `POST /evaluations/{id}/submit` (with the version). Another interviewer's evaluation: 404. A submitted evaluation: 409 on change. HR's `GET /interviews/{id}/evaluations` and the results in Step 34. Responses list every competency of the interview in its order, with null score and evidence when none.
- E9 Integrity: checks for the score range, the recommendation and status values, texts not blank, and a submitted evaluation having `submitted_at`, a recommendation and general feedback (a draft has no `submitted_at`); foreign keys (interview, interviewer) to `interview_interviewer` and (interview, competency) to `interview_competency`, with (evaluation, interview) tying each score to its evaluation's interview. The interview is locked for share (`InterviewLookup.lockAssigned`) while an evaluation is started, saved or submitted, so a cancellation waits. The lock is shared, so two changes of the same evaluation are kept apart by its version: a change committed in between (also one touching only scores) makes the other a stale-version 409. A concurrent second start is refused by the unique key (409). Fixed number of queries per operation. Requests keep the texts out of `toString`; logs name only IDs.
- E10 Tests: per-role access, assignment, interview statuses, incomplete drafts, submission rules, final after submission, stale versions, concurrent start, the lock, database constraints, bounded queries, OpenAPI; the migration's rollback through `BackendApplicationTests`.
- E11 Deferred: corrections (E5), a "not assessed" option per competency, a configurable recommendation vocabulary, rubrics by seniority, audit entries (AUD), hiring manager access (RPT), interviewers starting the interview.

Step 34 (HR's evaluations and scoring, EVA-04): decisions S1-S8 approved by the developer on 2026-12-22 ("approve all as recommended, implement step 34"), with S4 (partial results marked incomplete) and S2 (cancelled interviews keep what was submitted) as recommended.

- S1 One HR endpoint, `GET /interviews/{interviewId}/evaluations` (`@HrOnly`): `interviewers` (every assigned interviewer by name, with `progress` NOT_STARTED, IN_PROGRESS or SUBMITTED and `submittedAt`), `evaluations` (the submitted ones in full, each with the interviewer's own `overallScore`), and the results: `competencies`, `overallScore`, `mandatoryThresholdsMet`, `complete`.
- S2 Any interview, in any status; a draft or scheduled one lists its interviewers as NOT_STARTED with empty results; a cancelled one keeps what was submitted (E6); unknown: 404. Drafts count only as IN_PROGRESS: never shown, never scored (E7).
- S3 Scoring (`EvaluationScoring`, E4): per interviewer Σ(score × weight) ÷ Σ weights; per competency, in the interview's order, the copied name, weight, mandatory flag and minimum, each interviewer's score, the mean (`combinedScore`) and `interviewersDisagree` (scores 2 or more apart); the combined `overallScore` from the unrounded means; per mandatory competency with a minimum `thresholdMet` (the exact mean reaches the minimum: a mean just under it is not met even when it displays as the minimum, review of Step 34) and `interviewersBelowMinimum` (also when the mean reaches it), otherwise `thresholdMet` null; `mandatoryThresholdsMet` false when any is not met, reported next to the overall score and never folded into it. Two decimals, half up, rounded once from the exact value (every value is a fraction of whole numbers until then). Recommendations stay with each evaluation, never combined. Calculated on every read, never stored.
- S4 Partial results: while some interviewers have not submitted, the results come from the submitted evaluations and `complete` is false (the progress list shows who is missing); without any, the scores and `mandatoryThresholdsMet` are null.
- S5 `InterviewLookup.find` (any interview, for HR: interviewer IDs and the copied competencies with weights and thresholds, no question content) and `UserAccountLookup.findAll`; the scoring is a plain class in the evaluation module.
- S6 A fixed number of queries (the interview, its interviewers and competencies, the evaluations with their scores in one query, the users); responses keep the texts out of `toString`.
- S7 Tests: scoring unit tests (the roadmap example 3.80 with its threshold not met, exact half-up rounding, no double rounding, disagreement at 1 and 2 points, an interviewer below a met minimum, a mandatory competency without a minimum, no submissions, weights not totalling 100); API (roles, progress, drafts hidden and unscored even when fully scored, complete, a scheduled and a draft interview, a cancelled one, unknown, a user with HR and INTERVIEWER); bounded queries; OpenAPI.
- S8 Deferred: the hiring manager's access and the report (Phase 9), recording the final human decision (Phase 9), interviewers seeing the combined results, an audit entry when HR reads the feedback (AUD), a configurable disagreement gap.

| ID | Title | Priority | Status | Dependencies |
|---|---|---|---|---|
| EVA-01 | Phase 8 design decisions E1-E11 | Critical | 🟢 Done (approved 2026-12-22) | INT |
| EVA-02 | Migration 015: `evaluation`, `evaluation_score` with FKs, checks, indexes and rollback; `InterviewLookup` | Critical | 🟢 Done (Step 33, `6b93b1e`) | EVA-01 |
| EVA-03 | Interviewer's evaluation backend: start, mine, get, save draft, submit (E2, E3, E5, E6, E8, E9), with tests (E10) | Critical | 🟢 Done (Step 33, `6b93b1e`) | EVA-02 |
| EVA-04 | HR backend: evaluation status per interviewer, submitted evaluations, scoring and thresholds (E4, E7) | Critical | In Progress (Step 34, not yet committed) | EVA-03 |
| EVA-05 | Development seed: evaluations for the seeded interviews | Medium | Planned (Step 35) | EVA-04 |
| EVA-06 | Interviewer screen: the evaluation form next to the workspace | Critical | Planned (Step 36) | EVA-03 |
| EVA-07 | HR screen: results on the interview's details | Critical | Planned (Step 37) | EVA-04 |

### Later chapters (not started)

Ticket breakdown happens when the chapter is the next to start.

| Chapter | Phase | Priority | Notes |
|---|---|---|---|
| RPT – Reporting | 9 | High | Open decisions: PDF format, HR visibility. |
| AUD – Audit and production readiness | 10 | Critical | Audit logging deferred by decision. Docker, CI/CD, end-to-end tests. |
| AI | 11 | Future | Out of MVP. |

---

## 3. Completed work

- Step 1 (commit `2f04c21`), approved 2026-12-18: FND-01 to 03, FND-05, DBI-01 to 03, SEC-01 and SEN-01 to 04. 115 of 115 tests passing.
- Step 2 (commit `f42240c`), approved 2026-12-18: COM-01 to COM-05. Review APPROVED WITH COMMENTS, low items fixed. Migration 002 applied to the Compose database and checked live.
- Step 3 (commit `f2f16c9`), approved 2026-12-18: ROL-01 to ROL-07, SEN-05, COM-06. Review APPROVED WITH COMMENTS, low items fixed. 267 of 267 tests passing. Migration 003 applied to the Compose database and checked live (10 changesets executed; unauthenticated reads 401, writes without CSRF 403, OpenAPI complete).
- Step 4 (commits `16954f6` and `a63c742`; the first is mislabeled "Engineering roles (Phase 3, Step 3)" and the second adds the OpenAPI tests), approved 2026-12-18: QBK-01 to QBK-07. Review APPROVED WITH COMMENTS, low items fixed (an edit without changes keeps the question's version; an empty `tag` filter is ignored; tags may not have surrounding whitespace). Beyond D1-D12: the shared `SeniorityLevelReference` gained `displayOrder`; the version history is sorted by `versionNumber` only. 349 of 349 tests passing. Migration 004 applied to the Compose database and checked live (19 changesets executed; unauthenticated reads 401, writes without CSRF 403, OpenAPI lists all 8 operations and the list item has no content).
- Step 5 (users: SEC-03, SEC-06, SEC-07, SEC-10, Step 5 part of SEC-12), commit `4b4e4b5`, approved 2026-12-19. Review APPROVED WITH COMMENTS; the medium items and most low items are fixed. 442 of 442 tests passing. Package `user`, migration 005, applied to the Compose database and checked live on 2026-12-19 (23 changesets executed; unauthenticated reads 401, writes without CSRF 403, OpenAPI lists all 7 operations without password fields). No administrator exists yet: the developer sets `TECHGAUGE_ADMIN_EMAIL` and `TECHGAUGE_ADMIN_PASSWORD` in `.env`. Beyond D1-D19: the caller's identity for the self rules (D7) is the principal name, which will be the user ID once login exists; a caller without a user ID is refused (403). Emails are limited to printable ASCII, so that Java's and PostgreSQL's lowercase conversions agree. `UserAccountLookup` moves to Step 6. Review items left as they are: the advisory lock key is a constant in the repository; the password policy has no list of common passwords (revisit for the Step 6 password change). The administrator rules are serialized with a PostgreSQL transaction-level advisory lock; without it, all four concurrency tests (deactivation, role removal, both mixed, first-administrator creation) failed in every repetition.
- Step 6 (login: SEC-05, SEC-11, SEC-04, Step 6 part of SEC-12), commit `14b87bb` (labeled like Step 5, "SEC – Authentication, authorization and users (Phase 2)"), approved 2026-12-19. Review APPROVED WITH COMMENTS; all medium items and the low items L1, L2, L3 and L7 fixed (L4 and L6 left as they are, L5 is the approved grace period). 485 of 485 tests passing. Migration 006 applied to the Compose database and checked live on 2026-12-19 (26 changesets executed; `refresh_token` and `app_user.tokens_valid_from` as designed; anonymous and invalid-token requests 401; login, `/me`, refresh with rotation and grace period, logout and deactivation behaved as designed with a temporary check user, which was deleted afterwards; OpenAPI lists the 5 endpoints without password or refresh token fields). Beyond D9-D19: the Boot 4 name of the approved dependency is `spring-boot-starter-security-oauth2-resource-server` (the old name is deprecated). `UserAccountLookup` and `UserCredentials` are the user module's public contracts; hashes never leave the module. Refresh tokens are not revoked one by one on deactivation and password resets; they are rejected because the user is inactive or the token is older than `tokens_valid_from`. Public endpoints ignore the `Authorization` header, so an expired access token sent along does not block the refresh. The authorization annotations (`TechnicalAdminOnly`, `AnyApplicationRole`, `Authenticated`, `PublicEndpoint`) and `CurrentUser` are in `common`, so that `security` depends on `user` and not the other way round. `@EnableScheduling` is in the new `config` package. Within the 10-second grace period, a copied refresh token also gets an access token (no new refresh token); this is the accepted cost of D13. The failed-login counter is updated with single SQL statements and `UserAccount` uses dynamic updates, so administrators' edits never overwrite it. Tests get a fresh signing key per run. The modules' CSRF tests were replaced by one test that sends missing, malformed, wrongly signed, expired, other-issuer, unknown-user, deactivated-user and pre-password-change tokens to every protected endpoint.

- Step 7 (frontend foundation: FRN-02), commit `2b6a587` (labeled "FRN"), approved 2026-12-19. Review APPROVED WITH COMMENTS, no blocking or major items; the minor items were fixed before the commit. 61 of 61 frontend tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors. Installed: `react-router` 8.5.5, and as dev dependencies `@testing-library/user-event` 14.6.15 and `@testing-library/jest-dom` 8.0.0. Checked live through the Vite dev server against the local backend with a temporary check user, deleted afterwards. Beyond the plan: the layout and navigation are in `app/`, not `shared/layout`, because they need the current user and `shared` never imports from features; `useAsync` takes a key that names the request; no `/me` call and no date formatting yet. A refresh that finishes after a logout is ignored, and the page to return to after the login must be a path within the application. The two-tab refresh risk is noted at FRN-05.

- FRN-03 Step 8 (seniority level screens: SEN-06, and the F1 backend change), commit `69f9f4c` (labeled "FRN"), approved 2026-12-19. Review APPROVED WITH COMMENTS, no blocking or major items; the minor items were fixed before the commit. 486 of 486 backend tests and 85 of 85 frontend tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors. A 409 for a stale `version` has the problem `type` `urn:techgauge:problem:stale-version` (`ConflictException.STALE_VERSION_TYPE`); other 409s have no `type` (Spring 7 leaves it out; RFC 9457 reads that as `about:blank`). Shared frontend: `TextAreaField`, `SelectField`, `ConfirmDialog` (native `<dialog>`; jsdom gets a minimal `showModal` and `close` in the test setup), `isStaleVersion`, `useHasRole`. After a status change, the details page shows the item returned by the backend; the "saved" message is removed from the history entry once shown; the status message area is always present. Checked live through the Vite dev server with temporary check users (administrator and HR) and a temporary level, all deleted afterwards. Left as it is after the review: the dialog's buttons are disabled while its action runs, and it does not close on a backdrop click.

- FRN-03 Step 9 (competency screens: COM-07), commit `4406e52` (labeled "FRN"), approved 2026-12-20. Review APPROVED WITH COMMENTS, no blocking or major items; the minor items were fixed before the commit. 105 of 105 frontend tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors; no backend change. The list is for every role; the details (with evaluation criteria), create, edit and status are for TECHNICAL_ADMIN, and non-administrators never fetch the details. Beyond the plan: the list, notice and status logic of the seniority pages moved to `shared` (`useListParams`, `PagedList`, `useNavigationNotice`, `useStatusChange`, `StatusFeedback`, `shared/styles/pages.module.css`), with the seniority tests unchanged. Long descriptions are cut to three lines in the lists. Checked live through the Vite dev server with temporary check users and competencies, all deleted afterwards.

- FRN-03 Step 10 (engineering role screens: ROL-08), commit `8d0c55e` (labeled "FRN"), approved 2026-12-20; FRN-03 is complete. Review APPROVED WITH COMMENTS, no blocking or major items; the minor items were fixed before the commit. 131 of 131 frontend tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors; no backend change. List and details for every role; create, edit, status (activation only at a total weight of 100) and the competency editor for TECHNICAL_ADMIN. The editor is its own page (`/engineering-roles/:id/competencies`), recorded in F6. Competency categories moved to `shared/domain`; `useListParams` accepts a check function. Selects load at most 100 levels or competencies and say so when there are more. Checked live through the Vite dev server with temporary check users and data, all deleted afterwards. Left as they are: row errors stay until the next save; leaving the editor discards unsaved changes without a warning (see FRN-04 Q3).

- FRN-04 Step 11 (question bank: list, details, create, edit details and status; QBK-08), commit `b0ebba0` (labeled "FRN"), approved 2026-12-20. Review APPROVED WITH COMMENTS, no blocking or major items; the minor items were fixed before the commit. 184 of 184 frontend tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors; no backend change. All question routes and the navigation item are for TECHNICAL_ADMIN only. Shared additions: `fieldErrors` with a path mapping (Q8), `useStatusChange` with a target value (Q7), `CheckboxGroupField` (Q4), `useUnsavedChangesWarning` (Q3), `formatDateTime` (Q9), `shared/api/options.ts`, text filters in `useListParams`. Checked live through the Vite dev server with temporary check users and data, all deleted afterwards. Left as they are: each checkbox of a group is described by the hint and the error; a server error on the competency cannot take the focus while its options are loading; the option loaders are duplicated in two features until a third needs them.

- FRN-04 Step 12 (question content versions; completes QBK-08 and FRN-04), commit `53bc1de` (labeled "FRN"), approved 2026-12-20. Review APPROVED WITH COMMENTS, no blocking items; the items were fixed before the commit. 200 of 200 frontend tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors; no backend change. New version (prefilled from the current content, sent with the question's `version`, reset after a conflict, refused for archived questions and for unchanged content as sent), history (newest first, paged, current marked) and read-only version view, all for TECHNICAL_ADMIN only. Checked live through the Vite dev server with temporary check users and data, all deleted afterwards. Open: Q-08 (whether the backend should also refuse an unchanged version).

- FRN-05 Step 13 (open tabs in step with logins and logouts; completes FRN-05), commit `0270cea` (labeled "FRN"), committed by the developer on 2026-12-20. No backend change and no new dependency.
  - `features/auth/tabSync.ts`:
    - opens the `BroadcastChannel` `techgauge-auth` while the application is mounted (`AuthProvider`), not when the module loads;
    - sends event names only, and passes on only known event names;
    - does nothing where `BroadcastChannel` is missing.
  - `session.ts`:
    - sends `logged-in` after a login and a password change, and `logged-out` after a logout (also when the server cannot be reached);
    - sends `login-ended` when a refresh returns 401 while the tab was logged in. A page load without a login sends nothing.
  - `receiveTabEvent`:
    - `logged-out` and `login-ended` end the login at once, without calling the server; refreshes still running are ignored (the generation counter).
    - `logged-in` refreshes once through the existing single-refresh path. A failure to reach the server is ignored until the tab's next request.
  - The anonymous state records why a login ended while the tab was logged in: `expired`, `expired-elsewhere` or `logged-out-elsewhere`.
    - The login page shows "Your login has ended. Log in again." or "You have been logged out in another tab." in an always-present status region.
    - After an end in another tab, the next login starts on the home page. After the tab's own expiry it still returns to the page that was open.
  - `RequireAuth`, on a different user without a logout in this tab:
    - it renders only a redirect to the home page, so every page is unmounted;
    - the home page starts again with "You are now logged in as <name> in this tab too." (the home page gains a status region for notices).
  - Deviations from the plan:
    - A third event name, `login-ended`: a receiving tab otherwise cannot tell a logout from an expired login, and T3 shows a different message for each. It carries no data either.
    - T5 is implemented with a redirect instead of a remount keyed by the user ID. The redirect already unmounts every page, and the keyed remount mounted the home page before the redirect arrived, so a tab that was on the home page missed the notice. Navigations are transitions in React Router, so the redirect stays until the address has moved on (tracked by the location key).
  - Tests:
    - `test/fakeBroadcastChannel.ts` replaces `BroadcastChannel` in every test (`test/setup.ts`), so that test files running in parallel never reach each other.
    - `tabSync.test.ts` (4) and `OtherTabs.test.tsx` (12) cover each case of T7, the user switch with the home page already open, and the same user logging in again.
  - Frontend checks: 216 of 216 tests passing (16 new), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors.
  - Mutation checks: each of these made the related tests fail:
    - ignoring the messages;
    - passing on unknown messages;
    - sending `login-ended` on a page load;
    - returning to the old page after a logout elsewhere;
    - dropping the redirect for another user.
  - Review of Step 13 on 2026-12-20: APPROVED WITH COMMENTS, no blocking or major items.
    - The review confirmed:
      - the messages carry no data, and unknown ones are ignored;
      - a message from another tab or any script of the origin can do no more than log the tab out or start a refresh;
      - concurrent refreshes stay within the SEC D13 grace period, and there are no announcement loops;
      - the channel lifecycle works under StrictMode;
      - a single tab behaves as before.
    - It judged the user-switch redirect worth keeping. The case occurs, for example, when a tab left open past the 8-hour expiry is still showing data and another user logs in in a second tab.
    - Fixed:
      - A `logged-in` arriving after a `logged-out`, while a refresh started earlier is still running, joined that refresh, whose result is ignored. The tab stayed logged out with a valid cookie. It now refreshes once more if the joined refresh was ignored and the tab is still logged out.
      - A login or password change in this tab raises the generation counter, so a refresh still running cannot replace the new login.
      - A message received while the tab is still checking its login, or could not reach the server, ends the check without "logged out in another tab". That message is only for tabs that were logged in.
      - A refresh that returns 401 in a tab that is already logged out keeps its message.
      - A user switch to a user who must change the password goes straight to the password change. The notice is carried there too, and that page gains a status region for it.
      - The redirect's state is one object per user, because `Navigate` navigates again when its state object changes.
      - The comment explains why the redirect is tied to the location key: navigations are transitions in React Router.
      - A new `shared/components/LiveStatus` fills its message in just after it is rendered, because screen readers often do not announce text that is already in a region when the page appears. It is used on the login page, the home page and the password change.
      - The empty login-page region takes no space.
      - `setRefreshHandler` forgets a refresh still running, so that one test cannot leave a pending refresh to the next.
    - Tests added:
      - the channel closes when the application unmounts;
      - a message while the login is being checked;
      - a `logged-out` then `logged-in` with a refresh still running;
      - a login here not replaced by a late refresh;
      - a user switch to a user who must change the password;
      - a logout announced when the server cannot be reached;
      - the next login after the tab's own expiry returning to the page that was open.
    - Mutation checks: each of these made the related tests fail:
      - removing the second refresh;
      - not raising the counter at a login;
      - ignoring the password change on a switch;
      - mentioning another tab during the check;
      - never filling the status region.
    - Frontend checks after the fixes: 223 of 223 tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors.
    - Left as they are:
      - A logout when the server cannot be reached still tells the other tabs (T2). They log out locally, but the cookie may still be valid, and a reload there restores the login.
      - Some "nothing happens" checks in the tests wait a fixed 20-100 ms.
      - The navigation notices of the earlier pages (`StatusFeedback` after create and save) are still in their region when the page appears. Moving them to `LiveStatus` is a small follow-up for a later step.
  - The check with two tabs of a real browser was left to the developer and has not been reported as done. It needs a browser:
    - log out in one tab: the other shows the login page with the message at once;
    - log in in one tab: the other, on the login page, logs in;
    - change a temporary password in one tab: the other leaves the password change;
    - the user switch cannot be produced through the screens in a normal session (a logout in one tab now logs out the others, and a new tab picks up the existing login); it is covered by the tests and can be skipped.

- Step 14 (development seed data; approved 2026-12-20 as recommended), commit `648966d`, committed on 2026-12-20 at the developer's request. Not reviewed. Its fixed UUIDs were replaced in Step 15 by lookups by code and name.
  - Migration 007 `007-seed-development-data.yaml`, Liquibase context `seed`, data only:
    - five seniority levels (`JUNIOR`, `MEDIOR`, `SENIOR`, `LEAD`, `PRINCIPAL`);
    - the nine competencies of `CLAUDE.md`;
    - four active engineering roles: Senior Software Developer and Senior Full-Stack Developer (`SENIOR`, 90 minutes), Software Architect and Technical Lead (`LEAD`, 120 minutes). Weights total 100, and each role has mandatory competencies with minimum scores.
    - Fixed UUIDs, and a rollback that deletes the rows.
  - `application.properties`: `spring.liquibase.contexts=main`; `application-local.properties`: `main,seed`. Recorded in `database-design.md` §1.
  - Tests:
    - `BackendApplicationTests` checks that the seed is not applied without the context.
    - `DevelopmentSeedTests` (3) applies it in its own container with a rollback test, and checks the content, the role rules (weights total 100, mandatory minimums, only active data) and reading a role through the API.
    - Removing `contexts=main` made both `BackendApplicationTests` tests fail.
  - Backend `./gradlew build` passing, 490 tests.
  - Applied to the developer's local PostgreSQL (port 5432, which `.env` now points at instead of the Compose database): 44 rows; all four roles total 100.
  - Known gap: there is no frontend competency, so the Senior Full-Stack Developer role has none. A "Frontend Development" competency can be added through the screens, or in a later seed changeset.

- Step 15 (numeric identifiers instead of UUIDs; approved by the developer on 2026-12-20 as recommended) commit `146853a` (labeled "uuid to id"), committed by the developer on 2026-12-20. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit) and checked live.
  - Decision: `bigint generated by default as identity` for every primary key; `Long` in Java, `number` in TypeScript. Recorded in `CLAUDE.md` §6, `architecture.md`, `database-design.md` §1 and `api-design.md`.
    - Trade-off accepted: numeric IDs can be guessed, so the backend's authorization check on every resource is what protects data (as before), never the ID.
  - One-time exception to "never modify an already executed migration", by the developer's decision: migrations 001-007 were edited in place, with no new migration. Every existing database must be reset: the developer's local PostgreSQL (port 5432) and the Compose database (port 5433). Liquibase refuses to start on a database whose recorded checksums changed.
  - Migrations:
    - Every `uuid` column is `bigint`; primary keys use `autoIncrement` (identity).
    - `refresh_token.family_id` is numbered by a new sequence `refresh_token_family_seq`, created in a new changeset inside migration 006.
    - Migration 007 (seed) no longer writes IDs. It finds rows by code or name, and its rollback deletes them by code or name. Fixed IDs would not advance the identity numbering, so the next row created would collide.
  - Backend:
    - `UUID` is `Long` in entities (`GenerationType.IDENTITY`), repositories, DTOs, path variables, services and the token subject.
    - A text that is not a number in a path or filter still returns 400.
  - Frontend:
    - IDs are `number` in the API types.
    - Select and checkbox values stay strings in the forms and are converted when the request is built.
    - IDs in the address are read by the new `shared/hooks/useIdParam` (`useIdParam`, `isId`). It replaces the UUID patterns of the question and engineering-role list filters.
    - The shared `useAsync` key accepts numbers.
  - Tests:
    - Test data inserts let the database number rows (`returning id`).
    - Rows that must not exist use IDs counted down from `Long.MAX_VALUE`.
    - New: `DevelopmentSeedTests.rowsCreatedAfterTheSeedAreNumberedAfterIt` and `useIdParam.test.tsx`.
    - Mutation check: one family number for every login made a security test fail.
  - Checks before the review:
    - Backend `./gradlew build` passing, 491 tests.
    - Frontend 238 of 238 tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors.
  - The developer reset the local database on 2026-12-20. Its schema has `bigint` identity on every primary key and `bigint` foreign keys, with the seed applied.
  - Live check through Vite (`http://localhost:5173/api/v1`) against the reset database, with two temporary users: 30 of 30 checks passed.
    - Logins: the user ID is a number in the login response, in the token subject and in `/me`.
    - IDs: seeded rows have numeric IDs, and a new level is numbered after the seeded ones.
    - Competencies: create, read and update by numeric ID.
    - Engineering roles: create with a numeric level ID, replace competencies, and filter by level.
    - Questions: create with numeric competency and level IDs, a new version, the version history, an earlier version, and the filters.
    - Bad IDs: text in a path or a filter returns 400; an unknown ID returns 404.
    - Guessing IDs: HR gets 403 for a question, a competency and a user read by their number.
    - Logins and refresh: a refresh rotates; a logout ends its family; another login of the same user keeps refreshing.
    - The temporary data was removed afterwards (all counts 0); the developer's backend and Vite were not touched.
  - Review of Step 15 on 2026-12-20: APPROVED WITH COMMENTS, no blocking or major items.
    - The review confirmed:
      - no UUID left in code;
      - identity on every primary key and `bigint` foreign keys;
      - no `==` on `Long` IDs;
      - token subjects that are not numbers rejected safely;
      - refresh-token families unchanged in strength;
      - no endpoint relying on unguessable IDs;
      - consistent string and number handling in the frontend.
    - Fixed:
      - `isId` accepts only whole numbers that JavaScript holds exactly (`Number.isSafeInteger`). It accepted 19-digit values, and `9223372036854775807` would have been sent as a different number. The test now checks the limit (2^53 - 1 accepted, 2^53 and 2^63 - 1 rejected).
      - The stale wording in decision D7 (QBK) and in the roadmap.
      - A stray blank line in `ResourceNotFoundException`.
    - Tests added:
      - `SeniorityLevelApiTests` checks that a non-numeric ID and a number beyond the range of IDs both return 400 with a problem body (`application/problem+json`, status, field `id`).
      - `Competency.test.tsx` checks that an address with an invalid ID shows the error without a form. Its fake backend now answers a non-numeric ID with 400, as the backend does.
    - Left as they are:
      - An invalid ID in the address still sends one request that the backend rejects (400), and the page shows its error state rather than "not found". This is safe and keeps the pages simple.
      - The seed's rollback deletes by name and code, so it would also remove rows created with the same names. This is accepted for development-only data.
      - `Long.valueOf` accepts forms like `007` in a token subject. This is harmless, because only the backend creates and signs the subject.
  - Checks after the fixes:
    - Backend `./gradlew build` passing, 491 tests.
    - Frontend 240 of 240 tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors.
  - Timing-dependent frontend tests: in two of four full runs while the machine was busy, a few tests failed by timeout in flows not changed by this step (question create and errors, a seniority-level status dialog). The suite passed fully twice in a row afterwards, and the question tests passed alone.
    - To watch: if it recurs on an idle machine, the fixed waits and the 5-second default timeout in the fake-backend tests should be reviewed.
  - Note: JavaScript numbers are exact up to 2^53; identity values stay far below that.

- Step 16 (modern visual design), commits `98dc590` and `3e52b21` (both labeled "UI redesign"; the second holds the last review fixes: the quiet loading state, the status-colour test and `architecture.md`), committed by the developer on 2026-12-20. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Approved by the developer on 2026-12-20: the Inter font bundled with the app, light mode only, and a left sidebar.
  - New dependency, approved: `@fontsource-variable/inter` 5.3 (OFL-1.1). The font files are served with the app, with no request to Google; only the character sets a page uses are downloaded.
  - `index.css`:
    - new colour settings: slate greys, an indigo accent, and success, warning and danger colours, with text meeting WCAG AA;
    - rounder corners and light shadows;
    - Inter, with a heading scale;
    - hover, pressed and focus states on buttons and inputs;
    - tables shown as cards with an uppercase header and a highlight on hover.
  - `AppLayout`: a dark sidebar with the app name, the menu and the account, which becomes a bar above the page below 56rem. The same landmarks as before: header, `nav "Main"` and main.
  - New `shared/components/StatusBadge` (`StatusBadge`, `ActiveBadge`): statuses shown as coloured labels whose text carries the meaning. Used on the list and details pages of seniority levels, competencies, engineering roles and questions. `STATUS_TONES` in `questionbank/types.ts` gives Draft amber, Active green and Archived grey.
  - Other styles:
    - the login and password pages are a card on a soft gradient;
    - filters, details and forms are cards;
    - empty states are dashed cards, and errors a red card with a bar on the left;
    - the dialog has a blurred backdrop.
  - No behaviour changed.
  - Review of Step 16 on 2026-12-20: APPROVED WITH COMMENTS, no blocking items. The reviewer computed the contrast ratios with the WCAG formula; nothing was viewed in a browser.
    - Fixed (major):
      - Focus on inputs was invisible in Windows high-contrast mode, where the shadow ring is removed (WCAG 2.4.7). Inputs now keep a transparent 3px outline, which that mode draws.
      - Input borders were 1.5:1 against white (WCAG 1.4.11 asks 3:1). They now use `--color-border-input` `#7d8799` (3.6:1 on white, 3.5:1 on surface-muted). Card and table borders stay light, as decoration.
    - Fixed (minor):
      - Secondary text was 4.3:1 on the page background (pagination). `--color-text-muted` is now `#556377`, at least 5.6:1 on every background it is used on, and the comment in `index.css` states the rules.
      - The root font size is `93.75%` instead of `15px`, so the user's own font size setting applies.
      - Below 56rem a wide table scrolls sideways inside its card.
      - The row highlight applies only to list rows whose header is a link, not to read-only tables or the competency editor.
      - Loading is quiet text (`.loading`) instead of the dashed card used for empty lists, so lists do not flash a card on every search.
      - Transitions are switched off when the system asks for reduced motion.
      - Fixed colours in the badges, the error card and the sidebar became settings in `index.css`. Only the decorative gradients keep fixed colours. The unused `--color-primary-soft` was removed.
      - `architecture.md` lists Inter, the design settings in `index.css`, `StatusBadge`, `LiveStatus` and `useIdParam`.
    - Test added: `questionbank/types.test.ts` checks the status colours (Active green, Draft amber, Archived grey) for every question status.
    - Left as they are:
      - Inter's licence text (OFL-1.1) is in the npm package but not copied to `dist/`. This is fine for an internal application and must be added if the application is ever distributed.
      - The decorative "TG" logo text is 4.2-4.5:1. It is hidden from screen readers.
      - The content area stays left-aligned next to the sidebar on very wide screens.
  - Checks after the fixes: 244 of 244 frontend tests passing, `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors.
  - Not checked by Claude: how it looks in a browser; the developer's check is still recommended. Worth a look: the sidebar; a list at about 400px wide (scrolling table); a field in focus with Windows high-contrast on. Logging in a temporary user in the developer's browser would also switch the developer's open tabs (FRN-05), so the developer checks it in the running Vite (it reloads changes automatically).

- Step 17 (question bank development data), commit `9305950` ("questions seed"), committed by the developer on 2026-12-20. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Approved by the developer on 2026-12-20.
  - New migration `008-seed-question-bank.yaml`, context `seed` (applied only with the local profile), included after 007. Migration 007 is not changed: it is already applied in the developer's database.
  - 18 questions, two for each seeded competency, covering all five question types and all four difficulties (one Basic), each with one to three seniority levels, two or three tags, a full five-level rubric, follow-up questions and, for three of them, a practical scenario.
  - 15 Active, 2 Draft (virtual threads, mentoring) and 1 Archived (memory leak), so all three badges appear. "How G1 garbage collection works" has two versions, so the version history has something to show. Creation dates are spread over the last 60 days.
  - Rows are found by title, competency name and level code, never by ID. Statements are not split, so the texts may contain semicolons. The rollback deletes the seeded questions by title, with their versions, follow-ups, tags and levels.
  - Tests: `DevelopmentSeedTests` has 3 new tests: two questions for every active competency and all three statuses; every question complete (a level, a tag, one version for each number up to the current one, the row version matching); a seeded question read through `GET /api/v1/questions/{id}`. The class also rolls back the changesets and applies them again (`test-rollback-on-update`).
  - Review of Step 17 on 2026-12-20: APPROVED WITH COMMENTS, no blocking or major items. The reviewer checked every row against the application's rules (lengths, tag format and count, durations, follow-up count), the timestamps, the SQL and the rollback order, and found no factual errors in the content. Fixed:
    - The backlog claimed four difficulties while the seed had three: "Race condition in a counter" is now Basic.
    - Row versions now match what `QuestionService` would leave: a question starts as a draft with version 0, and each status change and each added version adds 1. Active questions have 1, the archived one 2 (with a later update date), and the G1 question 2. The test that restated the old, wrong rule now checks this rule.
    - The tests count every intended row (18 questions, 37 level links, 45 tags, 19 versions, 21 follow-ups), the statuses (15 Active, 1 Archived, 2 Draft), the difficulties, and a follow-up for every current version, so a typo that drops rows fails a test.
    - A precondition skips the changeset (marked as run, with a message) if a question with a seeded title already exists, so the seed never attaches data to a question the developer created. The comment, `database-design.md` and this entry state that the rollback deletes by title.
    - Content: the N+1 follow-up now says that a join fetch of a collection breaks pagination; the virtual threads question compares them with a fixed thread pool and says they are not pooled; the two leadership questions for leads and principals are Advanced.
    - `database-design.md` describes migration 008; the roadmap has a Step 17 row.
  - Not tested: the precondition's skip path (it would need a database with a clashing title before the seed runs). The check itself runs in every seeded test database.
  - Checks after the fixes: `./gradlew build` passing, 495 backend tests (`DevelopmentSeedTests` 8).
  - Applied to the developer's database when the backend restarted (`databasechangelog`: 008 EXECUTED on 2026-12-20 18:59). Checked by Claude: 18 questions, 37 level links, 45 tags, 19 versions, 21 follow-ups; 2 questions for each of the 9 competencies; 15 Active, 1 Archived, 2 Draft; 1 Basic, 7 Intermediate, 9 Advanced, 1 Expert; row versions 0 (drafts), 1 (active), 2 (archived, and G1 with two versions). The question IDs are 3 to 20: IDs 1 and 2 were used by the temporary questions of the Step 15 live check, which were deleted, and an identity column does not reuse numbers.

- Step 18 (questions on the competency details page), commit `6de421e` ("question list on competency"), committed by the developer on 2026-12-20. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Approved by the developer on 2026-12-20.
  - Frontend only: the backend already filters questions by competency (`GET /api/v1/questions?competencyId=`), and both the competency details and the questions are for technical administrators only.
  - New `questionbank/components/CompetencyQuestions`: a "Questions" section (a labelled region) with the first page (20) of the competency's questions in every status, sorted by title: title linked to the question, type, difficulty, seniority levels and a status badge. With more than one page, "Showing 20 of N" and a link "View all N questions" to the question bank filtered to the competency (`/questions?competencyId=`). Loading (plain text, not announced), empty ("No questions use this competency yet.") and error states with Try again. The heading ID comes from `useId`.
  - `CompetencyDetailsPage` takes an optional `renderRelated` prop (a function of the competency's ID) and renders it under the details once the competency has loaded. `AppRoutes` passes `CompetencyQuestions`, keyed by the competency's ID, so features still never import each other; the pattern is recorded in `architecture.md`.
  - Tests (`Competency.test.tsx`, 5 new): the questions listed with all statuses and links, and the request filtered to the competency, first page, no status; the "View all" link to the filtered question bank; empty; failure and Try again, keeping the details; no question request when the competency cannot be loaded. The fake competency backend answers `/api/v1/questions` with an empty page by default.
  - Not tested separately: the details page without the `related` prop (the optional call is the only code for that case).
  - Review of Step 18 on 2026-12-20: APPROVED WITH COMMENTS, no blocking items. The reviewer read the code and did not run commands. Fixed:
    - Major: moving from one competency to another on the same page (browser back or forward, or a typed address) showed the previous competency's questions until the new ones arrived, and its table next to the error if they failed. The same was true of the details part of every details page: the shared `useStatusChange` kept the previous item while the next one loaded, so its status button would have sent the previous item's version (the backend would have refused it as a conflict). `useStatusChange` now uses only an item with the ID in the address, which fixes the four details pages (seniority level, competency, engineering role, question). The questions section is also keyed by the competency's ID, as a second safeguard: with the hook fixed, the section is rebuilt anyway.
    - New test: moving to another competency whose answers are delayed shows neither the previous details, nor its Deactivate button, nor its questions, and then shows the new ones. Checked to fail without the hook fix. The test renderer can now hand over the router's `navigate` (`test/LocationSpy.tsx`: `NavigateCapture`; `renderApp` option `onNavigate`), for moves outside the page.
    - The no-access test had lost its `describe('other roles')` block when the new tests were added; restored.
    - `related` renamed `renderRelated`; the section's heading ID comes from `useId`; its loading message is plain text instead of a second live region, so the created-notice test checks the single status message again, as before Step 18.
    - `architecture.md` names the render prop and the key, and says where such connections go if they grow in number; the roadmap has a Step 18 row.
  - Checks after the fixes: 250 of 250 frontend tests passing, `npx tsc -b`, `npm run build` and `npm run lint:docker` (0 warnings, 0 errors) passing. Not checked in a browser by Claude; the developer's check is recommended: open a competency, move to another, then press Back.

- Step 19 (interview templates backend, TPL-01 to TPL-08), commit `6531858` ("interview template"), committed by the developer on 2026-12-20. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Approved by the developer on 2026-12-20.
  - Public lookups: `EngineeringRoleLookup` (`find`, `findAll`, `findIdsBySeniorityLevel`, `findCompetencies`) with `EngineeringRoleReference` and `RoleCompetencyReference`; `QuestionLookup` (`findAll` with the current version in two queries, `findVersions`) with `QuestionReference` and `QuestionVersionReference`, never the content. `QuestionType`, `QuestionDifficulty` and `QuestionStatus` became public for them.
  - Migration 009: the three tables; checks for name, duration, status, weight, minimum score, allocated duration and display order; a partial unique index on the lower-case name of templates that are not archived; a unique constraint `(id, question_id)` on `question_version`, so that the foreign key `(question_version_id, question_id)` ensures the selected version belongs to the question and keeps it from being deleted.
  - Module `template`: entity `InterviewTemplate` with two ordered element collections (batch-loaded for lists), `TemplateStatus`, service with the D1-D9 rules, controller at `/api/v1/interview-templates` (technical administrators only). Details include `activationIssues`, the question counts per competency and the flags of each question.
  - Tests (68 at first, 80 after the review): `InterviewTemplateApiTests` 49 (access matrix, create and copy, invalid fields, inactive references, names, versions, archived read-only, competency and question rules, version updates, archived and moved questions, activation, active templates staying complete, lifecycle, list filters, invalid parameters), `InterviewTemplatePersistenceTests` 14, `InterviewTemplateConcurrencyTests` 2, `InterviewTemplateServiceTests` 3. Migration 009 is rolled back and applied again by `BackendApplicationTests`.
  - Docs: `api-design.md` §5.7, `database-design.md` §7 (its open question on published versions is closed), `architecture.md` (module dependencies), the roadmap.
  - Review of Step 19 on 2026-12-20: APPROVED WITH COMMENTS, no blocking or major items. The reviewer read the code and did not run the tests. It confirmed D1-D9, the bounded number of queries (about 9 for the details, constant for a list page), the two lazy element collections (no multiple-bag risk), the migration and its rollback, and the access rules. Fixed:
    - Boundary tests: 50 and 51 competencies and questions, weights totalling 101 and exactly 100, a name of 100 and 101 characters and a description of 2000 and 2001 (`InterviewTemplateApiTests`, 4 new).
    - `InterviewTemplateOpenApiTests` (2): the seven operations, the list parameters, `activationIssues`, and template questions without content.
    - Direct lookup tests: `EngineeringRoleLookupTests` (3) and `QuestionLookupTests` (3): known, unknown, repeated and no IDs; the roles of a seniority level, active or not; role competencies in display order; current and other versions.
    - `QuestionLookupService` fails with a clear message ("Question N has no version M") instead of a null pointer if a question has lost its current version (tested).
    - `InterviewTemplateService.references` says that the foreign keys guarantee every reference it loads.
    - Kept, by decision: an active template's role can change (D2).
    - Left as they are: the `0` sentinels in the name check and the list filter (documented), the index on `question_version_id` alone, no index on `status` yet.
  - Checks after the fixes: `./gradlew build` passing, 575 backend tests (80 for Step 19). Not applied to the developer's database yet: checked on 2026-12-20 at 22:35, the backend on port 8080 was still the process started at 18:59 (before Step 19), and `databasechangelog` had no 009 changesets. Liquibase applies migration 009 when the backend restarts. The developer restarted it at 22:36; the 8 changesets of 009 were applied at 22:36:49.
  - Live check on 2026-12-20 against the developer's backend through Vite, with two temporary users (TECHNICAL_ADMIN, HR) and the seeded data: 25 of 25 passed. HR refused (403); a draft from "Senior Software Developer" with its 6 competencies copied in order (total 100), the role's duration and seniority, and the missing questions listed; activation refused while incomplete (409); a draft question refused (400); one active seeded question per competency added (the G1 question at its current version 2, no question content in the response, no activation issues left); activated; kept complete (400 when a competency would lose its question); duplicate name ignoring case refused (409); found by the status, name and seniority filters; archived, read-only (409), stale version refused (409 with the stale type), reactivated. The template and the users were deleted afterwards and checked (0 left).

- Step 20 (interview template development data, TPL-09), commit `806b02d` ("interview template"), committed by the developer. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Approved by the developer on 2026-12-20 (S1-S5 as recommended).
  - New migration `010-seed-interview-templates.yaml`, context `seed` (local profile only), included after 009. Migrations 007 and 008 are not changed.
  - The three example templates of `requirements.md` §4.5, built from the seeded roles and questions:
    - Technical Screening: Senior Software Developer, 30 minutes, active; Java and JVM 40 (mandatory, minimum 3), Spring Framework 35 (mandatory, minimum 3), Database Design 25; one question each, 10 minutes each.
    - Senior Developer: Senior Software Developer, 60 minutes, active; the role's six competencies and weights; six questions (60 minutes allotted). It keeps version 1 of "How G1 garbage collection works", so it shows that a newer version is available.
    - Architecture Interview: Software Architect, 90 minutes, draft; the role's six competencies and weights; five questions (80 minutes allotted) and none for Leadership, its only activation issue. Adding "Handling a technical disagreement in the team" makes it ready to activate.
  - Rows are found by role and competency name, question title and version number, never by ID. Row versions and times are as the service would leave them (0 when created, plus 1 for each replaced list and the activation; each template is younger than the question versions it uses, and the Senior Developer template, created 9 days ago, is older than the G1 question's second version, 7 days old). Skipped (marked as run) if a template with a seeded name exists, ignoring case. The rollback deletes the three templates by name, so it would also delete a template the developer created with a seeded name.
  - Tests: `DevelopmentSeedTests` had 3 new tests at first (11 in all), 5 after the review (13): the three templates with role, duration and status, and every row counted (3, 15, 14); the service's rules (weights total 100, only active questions of one of the template's competencies, every competency of an active template has a question, the draft lacks one only for Leadership); the templates read through the API (the G1 flag, no question content, the draft's activation issue, the list of active templates). The class also rolls back the changesets and applies them again.
  - Docs: `database-design.md` §1 (migration 010), the roadmap.
  - Review of Step 20 on 2026-12-20: APPROVED WITH COMMENTS, no blocking or major items. The reviewer read the code and checked the data by hand; it did not run the tests. It confirmed the counts, the weights, the copies of the roles, the questions, the minutes, the display orders, the row versions, the order after 009 and the rollback. Fixed:
    - The Senior Developer template was dated 21 days ago (last changed 20), older than three of its question versions (15, 12 and 10 days old). Now created 9 days ago and changed 8 days ago: younger than every version it uses, older than version 2 of the G1 question. Migration 010 was not applied anywhere yet, so it could still be changed.
    - New checks in `seededTemplatesMeetTheRulesOfTheService`: every pinned version existed when its template was created (fails with the old dates: 4 rows), and the row versions (3, 2, 1). New test `templatesBuiltFromARoleKeepItsCompetencies`: Senior Developer and Architecture Interview have exactly their role's competencies, weights, mandatory flags, minimum scores and order. The API test also checks that Technical Screening has 30 minutes allotted and no activation issues.
    - New test `templateDetailsNeverContainTheQuestionsContent`: no value in the details of any seeded template equals a text, expected answer or rubric level of any version of its questions (the earlier check looked for a field the response never had).
    - `database-design.md` and the changeset comment state that the rollback deletes by name.
    - TPL-09 status uses the legend's values.
    - Left as they are: a renamed seeded role, competency or question would make the joins drop rows silently (as in 008; caught by the counts on new databases); two senior-level questions in the lead-level Architecture Interview (no rule forbids it, and the lead-level questions are used already).
  - Checks after the fixes: `./gradlew build` passing, 580 backend tests. The developer restarted the backend on 2026-12-21 at 11:52; changeset 010 was EXECUTED at 11:52:35.
  - Data check on 2026-12-21 in the developer's database: the three templates (IDs 2-4; 1 went to the Step 19 live check's template), roles, durations, statuses, row versions 2, 3 and 1, 6/3/6 competencies totalling 100, 6/3/5 questions with 60/30/80 minutes allotted, and no pinned version younger than its template. Through Vite with a temporary TECHNICAL_ADMIN user: 13 of 13 passed (the list and its counts, the active filter, Technical Screening with G1 at version 2 and no issues, Senior Developer with G1 at version 1 flagged as having a newer version, Architecture Interview a draft at the LEAD level whose only issue is Leadership with 0 questions, and no question content). The user was deleted afterwards; the three templates stay.

- Step 21 (interview template screens, TPL-10), commit `2ab26a6` ("interview template"), committed by the developer on 2026-12-21. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). The Step 20 data check was committed before it as `eea1068`. Approved by the developer on 2026-12-21 (U1-U6 as recommended).
  - New feature `features/template/` (technical administrators only, like the backend; HR read access comes with INT): sidebar item "Interview templates" after "Question bank"; pages `/interview-templates`, `/new`, `/:id`, `/:id/edit` behind the existing technical-administrator route guard.
  - List: search by name, filters engineering role, seniority level (both including inactive ones, marked) and status, kept in the address; columns name, role, level, duration, numbers of competencies and questions, status.
  - Details: status, role (linked), seniority level, duration, time allotted against the duration, description, created and last changed. Competencies with weight, mandatory, minimum score and number of questions ("No questions" badge; inactive competencies marked). Questions in order, linked to the question bank, with type, difficulty, allotted and estimated minutes, the version used ("Version 2 available" badge), an archived or draft question and a question whose competency is not in the template marked. Never the questions' content. Edit for draft and active templates; Activate, Archive (with confirmation) and Reactivate as for questions. A draft's activation issues are listed, and Activate stays disabled with them as its description; reactivation is left to the backend, whose refusal is shown. Archived templates say they are read-only. A note above both sections said that the competencies and questions could not be edited here yet (replaced in Step 22 by the links to the editors).
  - Create and edit: one form (`InterviewTemplateForm`): name, description, role (active roles with their seniority level; an inactive current role is kept), duration (optional when creating, with the chosen role's default in the hint; required when editing). Editing explains that a role change keeps the competencies and questions (D2). Checks in the browser, the backend's field errors and conflicts, the stale-version message with reload, the warning before unsaved changes are lost and the confirmation before Cancel discards them. Archived templates get no form.
  - Shared (U5): `shared/domain/lifecycleStatus.ts` (statuses, labels, badge tones, allowed changes) and `shared/domain/questionMetadata.ts` (question types and difficulties) moved out of `questionbank/types.ts`, which re-exports them, so the question pages are unchanged. `DateTime` moved from `questionbank/components` to `shared/components` (three question pages import it from there).
  - Tests: `features/template/pages/InterviewTemplate.test.tsx`, 26 tests at first (34 after the review) with an in-memory backend: access for every role; the list, its filters in the address (invalid values ignored), search and empty states; the details with every mark and no content; activation blocked with its reasons, activation, a refused reactivation, archiving with confirmation and reactivation, a stale version, a missing template; creating with and without a duration, the browser's checks, the backend's errors, discarding; editing with a role change, the required duration, an inactive role kept, a conflict, an archived template.
  - Docs: `architecture.md` (frontend structure), the roadmap.
  - Review of Step 21 on 2026-12-21: APPROVED WITH COMMENTS, no blocking or major items. The reviewer ran the tests (276) and the build, and confirmed that the types and requests match the backend DTOs, the status actions per status, the stale-version handling, the accessibility of headings, captions, labels and descriptions, and that no question content is loaded. Fixed:
    - The edit page no longer falls back to the old duration (`values.durationMinutes ?? current.durationMinutes`, unreachable because the form requires it): the form's props are a union, and editing hands over `durationMinutes` as a number.
    - The inactive-role hint said that the role could not be chosen again once another was chosen; it can until the template is saved. Now: "once you save the template with another role, you cannot choose it again".
    - The activation issues are keyed by position (two questions may share a title) and turned into sentences without failing on an empty text.
    - The "Notes" cell shows a dash when there is nothing to note; the note that the competencies and questions cannot be edited yet stands above both sections.
    - 8 new tests: an active template that no longer meets the rules (its issues, a repeated issue shown twice, no Activate), archiving a draft, a refused archive, durations that are empty, 481 or not whole when editing, saving a template that keeps its inactive role, the edit form's discard confirmation (and leaving at once without changes), a missing template on the edit page.
    - Left as they are: a non-numeric duration on create (for example "1e") counts as empty, so the role's default is used (fixing it needs the input's `validity.badInput`); the role and seniority level options are loaded by each feature's `api.ts`, as before (sharing them would be a separate refactor); `questionbank/types.ts` re-exports the shared labels instead of the question pages importing them directly.
  - Checks after the fixes: `npm test` 284 passing (250 before Step 21), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors. The new pages compiled in the developer's running Vite (HTTP 200 for each module, checked before the review). Not checked in a browser yet: the developer's check of the three seeded templates is recommended (Architecture Interview: Activate disabled with the Leadership reason; Senior Developer: "Version 2 available").
- Step 22 (interview template editors, TPL-11), commit `4cc0f0e` ("interview template"), committed by the developer on 2026-12-21. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Approved by the developer on 2026-12-21 (E1-E7 as recommended).
  - E1 Pages: `/interview-templates/:id/competencies` and `/interview-templates/:id/questions`, keyed by the version like the role's competency page. The details page links to them ("Edit competencies", "Edit questions") for drafts and active templates; the "cannot be edited here yet" note is gone. Archived templates get no editor.
  - E2 Backend: `TemplateQuestionResponse.currentQuestionVersionId`, the ID to send as `questionVersionId` to take the newest version (additive; `api-design.md` §5.7, API and OpenAPI tests).
  - E3 Shared: `shared/hooks/useOrderedList` (move up and down, add at the end, remove, focus after a move or removal, announcements), now also used by `RoleCompetencyEditor` (its 26 tests pass unchanged). The editor CSS moved from `engineeringrole/components/RoleCompetencyEditor.module.css` to `shared/styles/listEditor.module.css` (`.weight` renamed `.narrow`).
  - E4 `TemplateCompetencyEditor`: weight, mandatory, minimum score (only for mandatory), number of questions, order, remove; only active competencies can be added, inactive ones in the set are marked. Browser checks: weights 1-100, total at most 100, exactly 100 for an active template. A note says removed competencies' questions stay in the template, marked.
  - E5 `TemplateQuestionEditor`: allotted minutes (optional, 1-120, estimate shown), version with "Use version N" when a newer one exists, archived or draft questions and questions outside the template's competencies marked, order, remove; "Time allotted: X of Y minutes", with a "Longer than the interview" badge that does not block saving.
  - E6 `QuestionPicker` below the list: the template's saved competencies (the first without questions chosen first), title search, "Only questions for <level>" (on by default), active questions only, paged; questions already in the list show "Added" (`aria-disabled`, so the focus stays). The template feature calls `/questions` through its own `api.ts` (`listQuestionCandidates`).
  - E7 Both editors: the backend's row errors on their rows by the submitted index, list errors (`competencies`, `questions`, for example "an active template must stay complete") as sentences, the stale-version message with reload, the warning before unsaved changes are lost and the confirmation before Cancel discards them; an active template explains that it must stay complete.
  - Tests: `pages/TemplateEditors.test.tsx` (28, with an in-memory backend for both `PUT` endpoints, `/competencies` and `/questions`) and `shared/hooks/useOrderedList.test.tsx` (3).
  - Review fixes:
    - M1: a question removed and added again before saving showed its current version, while the backend keeps the version the saved template had. It now gets its saved row back (its version and "Use version N"). Test added; it fails without the fix.
    - M2: an error of a question or competency itself (for example "refers to a question that is not active") had no field to take the focus after a failed save; the row's Remove button, which the error describes, now takes it. Test added; it fails without the fix.
    - Tests added: the 50-competency limit; the archived question and the question outside the template's competencies saved unchanged; the competency error describing the row's Remove button.
    - Left as they are: the copied row-error mapping and save, cancel and conflict handling of the two template editors (and partly the role editor), to be extracted in a separate refactor if a fourth editor needs it; `JSON.stringify` for the unsaved-changes check (at most 50 rows). Already covered, though the review listed them as missing: the active template's "must stay complete" list error and the version error under a question's title (`shows the backend's errors…` test of the question editor), and the competency row error.
  - Checks: `npm test` 315 passing (284 before), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors; `./gradlew build` passing (580 backend tests); the new modules compile in the developer's running Vite (HTTP 200). Not checked in a browser yet.
  - After the commit: the developer restarted the backend; its OpenAPI description at `/v3/api-docs` lists `currentQuestionVersionId`, so "Use version N" works against it. A browser check by the developer is recommended: on Senior Developer, "Use version 2" for the G1 question and save; on Architecture Interview, add a Leadership question and see Activate become available.
- Step 23 (candidates backend, CAN-02 to CAN-05), commit `2e72ce6` ("interview template"), committed by the developer on 2026-12-21. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). The Step 22 backlog sync was committed before it as `6286f10`. Approved by the developer on 2026-12-21 (C1-C9 as recommended).
  - Migration 011 (`011-create-candidate-tables.yaml`): `candidate` and `candidate_application` with checks (no blank texts, lowercase email, statuses), `uq_candidate_email`, foreign keys to `candidate` and `engineering_role` with indexes, and the partial unique index `uq_candidate_application_open_role`. Rollbacks for the SQL changesets.
  - `common`: `@HrOnly` (`hasRole('HR')`); `EmailRules` (pattern, message, length, lowercase normalisation) moved out of `user/UserRules`, which now refers to it, so users and candidates share one email rule.
  - Module `candidate`: `Candidate` with its applications (`@OneToMany`, cascade, `@BatchSize` 100; newest first by date, then the one added last), `CandidateApplication`, `ApplicationStatus` (transitions, `isOpen`), `CandidateRepository` (search by name or email; role and status matched on the same application), `CandidateService` (rules C2, C3, C6; `markChanged` makes every application change increment the candidate's version), `CandidateController` (`@HrOnly`, seven endpoints). Requests leave personal data out of `toString`; the duplicate-email message has no address.
  - Tests: `CandidateApiTests` (the per-role matrix including users with HR among other roles, validation, normalisation, duplicates, versions, applications, transitions, list filters and sorting), `CandidatePersistenceTests` (every check, unique email, the open-application index, foreign keys), `CandidateConcurrencyTests` (a duplicate email and a second open application committed after the service checks, a status change against a newer version), `CandidateOpenApiTests` (endpoints; no phone, profile reference or notes in the list schema), `ApplicationStatusTests`. The existing security tests cover the new endpoints (authorization declared, none public).
  - Review fixes:
    - `appliedOn` had no lower limit: a date such as `-999999999-01-01` passed validation and the database refused it with a 500 (confirmed: the new test fails with 500 without the fix). Dates before 2000-01-01 are now refused with 400 ("must not be before 2000-01-01"), when adding and when editing.
    - The phone pattern allowed leading line breaks (`\s*`); now only leading spaces, like the other single-line fields. Test added.
    - Tests added: the list of 12 candidates with two applications each uses at most 4 statements (page, count, applications, roles; fails without `@BatchSize`); the requests' `toString` leaves personal data out (`CandidateRequestTests`).
    - Left as they are: adding an application answers 200 with the whole candidate (documented; the candidate's version covers it); the applications are sorted in memory as well as by `@OrderBy` (needed right after a change); `appliedOn` uses the server clock (one day of tolerance); the name and email search has no index (HR-sized data). Already covered, though the review was unsure: a second open application committed after the service check (`CandidateConcurrencyTests`).
  - Checks after the fixes: `./gradlew build` passing, 674 backend tests (580 before Step 23; 94 in the candidate module), including the migration rollback test.
  - Known limit: when two requests add the same email at the same moment, the database refuses the second (409 without the address), but Hibernate's SQL warning log line contains the duplicate key, so the address reaches the log in that race. Accepted for now; to be handled with the logging policy of AUD. The same applies to a failed check constraint (found in the review): `ApiExceptionHandler` logs it as unexpected, and PostgreSQL's message contains the failing row with name, email and notes. The service's own checks make it unlikely; the fix belongs in the shared handler (log only the SQL state and constraint name), recorded as AUD-01 below.
  - After the commit: the developer restarted the backend; the five changesets of migration 011 were EXECUTED at 16:28:27. Live check through Vite on 2026-12-21 with five temporary users (HR; HR and technical administrator; technical administrator; interviewer; hiring manager), removed afterwards with their candidates: 36 of 36 passed. Covered: 401 without login; 403 for the technical administrator, interviewer and hiring manager on the list, create and details, with no personal data in the answer; access for HR alongside another role; creation with normalised fields; a duplicate email refused without the address; invalid email and phone; update clearing omitted fields; the stale version; applications (NEW, today's date, trimmed reference, version increments), the second open application for a role, dates before 2000, of year -999999999 and two days ahead refused, newest first; status changes allowed and refused, the role change while IN_PROCESS, editing an open application, another candidate's application (404), search and the role and status filter on the same application, a withdrawn application neither reopened nor edited, and a new application for the same role afterwards.
  - The live-check record was committed as `6467937` ("candidates"), which contains only the roadmap row; this backlog update was not part of it and goes with the next commit.
- Step 24 (candidate development seed, CAN-06), commit `55b45be` ("candidates"), committed by the developer on 2026-12-21, together with the Step 23 backlog update. Reviewed (APPROVED, minor items fixed before the commit).
  - Changeset `012-seed-candidates.yaml`, context `seed` (local profile only), approved as S1-S5:
    - Five made-up candidates with `@example.com` addresses: Maria Jensen (all fields; Senior Software Developer, IN_PROCESS), Tomás Silva (Senior Software Developer REJECTED 200 days ago, then Software Architect NEW), Aisha Rahman (Technical Lead, ON_HOLD), Lukas Novak (Senior Full-Stack Developer, HIRED), Emma Clarke (no phone or profile; Senior Software Developer WITHDRAWN, then NEW again). Seven applications cover every status and the four seeded roles.
    - Row versions and dates as `CandidateService` leaves them: 0 plus one for each application added and each status change; the candidate is created a day before its first application and last changed with its latest application change; application dates from 3 to 200 days ago.
    - Rows found by email and role name, never by ID. Skipped (marked as run) if a candidate with a seeded email exists. The rollback deletes the five candidates and their applications by email.
  - Tests in `DevelopmentSeedTests` (3 new): the five candidates, seven applications, every status and every active role; the rules of the service (active roles, dates from 2000 to today, lowercase emails, timestamps and versions consistent, at most one open application per role through the unique index); the list, details and status filter through the API as HR, and 403 for the technical administrator. A misspelled role name in the seed makes the count test fail (checked). The rollback is covered by `test-rollback-on-update`.
  - Review fixes:
    - Aisha Rahman's version 3 matched only the path NEW, IN_PROCESS, ON_HOLD, while the service also allows NEW to ON_HOLD directly (version 2). Kept 3; the changeset comment now states the paths (HIRED and ON_HOLD through IN_PROCESS, the other statuses directly from NEW).
    - The versions were fixed values in the test; the test now derives each candidate's version from its applications and these paths and compares it with the stored one (checked: Aisha at version 2 makes it fail with "Aisha Rahman 2 3"). Javadoc line rewrapped.
    - Left as they are: no test that the seed is skipped when a seeded email exists (the earlier seeds have none either; the precondition has the same shape as 010); the seeded data is not checked for the interviewer and hiring manager (the candidate API tests of Step 23 cover the 403s).
  - Checks: `./gradlew build` passing, 677 backend tests (674 before).
  - To see the candidates, a user needs HR (C9). The developer can add HR to their own account once in Swagger UI: `GET /api/v1/users` for the ID and version, then `PUT /api/v1/users/{id}/roles` with `{"roles": ["TECHNICAL_ADMIN", "HR"], "version": <version>}`.
  - After the commit: the developer restarted the backend; changeset `012-seed-candidates` was EXECUTED at 16:45:59 (five candidates, seven applications, versions as seeded). Check through Vite on 2026-12-21 with a temporary HR user and a temporary technical administrator, removed afterwards: 17 of 17 passed. Covered: the list of the five in name order without phone, profile or notes; Emma Clarke's applications newest first; Maria Jensen's details with every field, IN_PROCESS and the date of 12 days ago; Emma Clarke without phone or profile; the filter for each of the six statuses; search finding Tomás Silva; 403 for the technical administrator; and that the seeded data behaves like data from the service (the HIRED application cannot change, the open application blocks a second one for its role, version 1 of Maria Jensen is stale). Every write was refused, so the seeded rows are unchanged.
  - This record was committed as `4b6e235` ("candidates").
- Step 25 (candidate screens, CAN-07), commit `9e98694` ("candidates"), committed by the developer on 2026-12-21. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Decisions F1-F7 approved as recommended.
  - New feature `features/candidate` (API, types, `CandidateForm`, four pages), using only `shared`. Routes `/candidates`, `/candidates/new`, `/candidates/:id`, `/candidates/:id/edit` in a new HR-only route group (C4); the backend enforces the same rule. Navigation item "Candidates" for HR, also on the home page.
  - List: search by name or email, "Applied for" (every role, inactive ones marked, F7) and application status filters, kept in the address (F3); name, email and the applications as role and status badge; no phone, profile reference or notes (C5).
  - Details: every field, internal notes, created and last changed; the applications newest first (role with "(inactive)", recruitment reference, applied-on date, status, last change). Application actions follow in Step 26.
  - Profile reference (F1): a link only for `http://` and `https://` addresses, opening in a new tab with `rel="noopener noreferrer"` and announced as such; anything else, such as `javascript:`, is text.
  - Form: the backend's checks (required name and email, lengths, `EmailRules` pattern, phone pattern), values trimmed, empty optional fields sent as null (cleared). The backend's field errors on the fields; a 409 other than a stale version is the duplicate email, shown on the email field (F2); the stale version offers the latest version; warns before changes are lost.
  - `formatDate` in `shared/format/date.ts` for dates without time, formatted as a UTC day so the date never moves with the time zone (F4). Status labels and badge tones in the feature (F5); the shared badge has three tones, so New, In process and Hired share the success tone, On hold is a warning, Rejected and Withdrawn are neutral. No candidate data in the page title (F6).
  - Tests: `Candidate.test.tsx` (25: access for HR and HR with another role, none for the other roles without requests; list, filters, search, empty and error states; details, the link and three values shown as text, not given values, not found; creating, checks, server errors, duplicate email, discarding; editing, clearing a field, duplicate email, conflict, discarding, not found) and `formatDate` (1). Making every profile reference a link fails the three text tests (checked).
  - Review fixes:
    - The form hint named only `https://`; it now says `http://` or `https://`, as the details page links both.
    - Tests added: `http://`, an upper-case `HTTPS://` and an address with spaces around it are linked, the spaces left out of the `href` (dropping `http` or the case-insensitive match fails them; checked).
    - The "(inactive)" text is one constant of the feature (`INACTIVE_SUFFIX`).
    - Left as they are: a filter whose roles cannot be loaded stays empty without a message, as in the template and question lists; recorded as FRN-06 for every list. `formatDate` and `formatDateTime` fail on a malformed value; the backend always sends valid dates.
  - Checks after the fixes: 344 frontend tests passing (315 before Step 25), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors. No backend change.
  - Browser check by the developer recommended; it needs HR on the developer's account (C9).
- Step 26 (application screens, CAN-08), commit `6de5dac` ("candidates"), committed by the developer on 2026-12-21. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Completes Phase 6. Decisions A1-A6 approved as recommended.
  - Routes `/candidates/:id/applications/new` and `/candidates/:id/applications/:applicationId/edit` in the HR-only group; "Add application" on the candidate details page, and for each open application an "Edit" link and a status change. Closed applications show "Closed" and no actions.
  - Status change (A1, A2): a select of the allowed next statuses (`APPLICATION_STATUS_CHANGES`, a copy of the backend's rules; the backend checks again) and "Change status", through `useStatusChange` (notice naming the role, outdated version, refusals). Hired, Rejected and Withdrawn are confirmed first, as they close the application for good. Accessible names carry the role ("Change status of Senior Software Developer").
  - `ApplicationForm` (A3, A4): active roles only; a role with another open application of the candidate is shown "(open application)" and disabled; the role is locked unless the application is new; an inactive current role is kept. Native date input from 2000-01-01 to the browser's today, filled with today when adding and always sent. Reference trimmed, empty sent as null.
  - Errors (A5, A6): the candidate's version on every request; the outdated version offers the latest one (forms keyed by version); field errors on the fields; the backend's 409 messages as the form error. The edit page refuses a closed or unknown application.
  - Test support: the in-memory candidate backend moved to `pages/candidateTestBackend.ts`, extended with the application endpoints and their rules, and used by both test files. `listEngineeringRoleOptions` takes `active`.
  - Tests: `Application.test.tsx` (14: access; adding with role choices, today's date, the new row; checks; refusal and conflict; editing a new application, an application in process, an inactive role, closed and unknown applications, conflict; status changes allowed and applied, confirmation for final statuses, refusal and conflict). Skipping the confirmation fails the final-status test (checked).
  - Review fixes:
    - An application dated after the browser's today (the API allows the server's today plus a day) could not be saved from the edit form without changing its date; the form's latest date is now the later of today and the saved date.
    - A saved active role missing from the role list (more than 100 active roles) showed as "Choose an engineering role"; the current role is now listed on its own whenever it is not among the options.
    - The in-memory test backend now checks the date range and the reference length like the backend. Tests added: the backend's field errors shown on the date and reference fields; the two fixes above (each fails without its fix; checked); `today()` late in the evening and at the turn of the year, the open and final statuses and `isWebAddress` (`types.test.ts`).
    - The comment of `isFinal` says it is about a status.
    - Left as they are: the latest date is computed at each render, so a page left open past midnight keeps the previous day as its limit until it renders again; reloading after a conflict starts the form again without the typed values (A5, as on every edit page). Already covered: cancelling the final-status confirmation sends nothing, and the routes are HR only.
  - Checks after the fixes: 364 frontend tests passing (344 before Step 26), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors. No backend change.
  - Browser check by the developer recommended, together with Step 25; it needs HR on the developer's account (C9).
- Step 27 (interviews backend for HR, INT-02 to INT-06), commit `c0b7bdc` ("interview template"), committed by the developer on 2026-12-22. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Decisions I1-I10 approved by the developer on 2026-12-21. Migration 013; package `interview`; lookups in `candidate`, `template`, `questionbank` and `user`. Migration 013; package `interview`; lookups in `candidate`, `template`, `questionbank` and `user`.
  - Review: APPROVED WITH COMMENTS, no high findings. Fixed: HR's details and write responses read the copied questions through a summary view (`InterviewQuestionSummary`) and never load the content (M1, tested with Hibernate statistics); rescheduling and changing interviewers while the application is on hold kept as is, documented and tested (M2); the test that expects a 500 explains that the status is incidental (M3); interviews without a time last also when sorting descending (L1); several interviews per application and template allowed and documented (L2). Left as they are: no extra index for the deferred foreign key (L3, covered by the unique key), the lock comment (L4), question titles read without a lock (L5, tiny window, content pinned by version).
  - Checks: `gradlew clean build` 778 of 778 tests passing (677 before Step 27). The lock test, the "no content loaded" test and the descending sort test were each checked to fail without their fix.
  - After the commit: the developer restarted the backend; the changesets of migration 013 were EXECUTED at 08:41:02 on 2026-12-22. Live check through Vite with three temporary users (HR and two interviewers) and the seeded candidates and templates: 22 of 22 passed. Covered: interviewer and template options (the two active Senior Developer templates for Maria Jensen's application); a draft created with its copied competencies and questions, the details without question content; an on-hold application, a template of another role and a past time refused; interviewers replaced, rescheduled, a stale version refused (409 with the stale type), scheduled, SCHEDULED to COMPLETED refused; a draft without a time for Emma Clarke listed last in both sort directions; the interviewer, status and `from` filters; 403 for an interviewer; a draft cancelled. The two interviews and the three users were deleted afterwards and checked (0 left).
- Step 28 (interviewer backend, INT-07), commit `c61f8e9` ("interview template"), committed by the developer on 2026-12-22. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Decisions I11-I18 approved by the developer on 2026-12-22. No migration.
  - `common/InterviewerOnly`; in `interview`: `InterviewerWorkspaceController` (same `/api/v1/interviews` path; `assigned-to-me` and `/{id}/workspace`), `InterviewerWorkspaceService`, `InterviewRepository.findAssignedPage` and `findAssignedById` (one interview by ID, user and statuses), `InterviewStatus.VISIBLE_TO_INTERVIEWERS`, content getters on `InterviewQuestion`; responses `AssignedInterviewResponse`, `InterviewWorkspaceResponse`, `WorkspaceQuestionResponse` (its `toString` leaves the content out), `InterviewerNameResponse`.
  - Tests: `InterviewerWorkspaceApiTests` (22: 401; 403 for HR, technical administrator, hiring manager, no role, and a caller without a user ID; HR endpoints still closed to interviewers; full content and order; no personal data beyond names; copy unchanged after question bank, competency and template changes; 404 when not assigned, unknown, removed, draft or cancelled; in progress and completed visible; HR and INTERVIEWER user only for their own assignments; list order, directions, status filter, refused statuses and sort field). `InterviewPersistenceTests` +2 (list at most 6 statements, workspace at most 8), `InterviewOpenApiTests` +1.
  - Review: APPROVED WITH COMMENTS, no high or medium findings. Fixed: the Javadoc wrap of `assignedTo`; the two `findAssigned` overloads renamed to `findAssignedPage` and `findAssignedById`; tests added: an unassigned interview answered exactly like an unknown one (same body apart from the ID), malformed IDs (400), and interviewers who became inactive or lost the role still named in the workspace and the list. Logging the reads of expected answers and rubrics is now ticket AUD-02 (deferred). Checked for the reviewer: `UserTokenAuthenticationConverter` reads the user and roles from the database on every request and refuses inactive users, so a deactivated or demoted interviewer loses access with the next request; the five rubric columns are NOT NULL (migration 013), so `getRubric` cannot meet a null.
  - Checks: `gradlew clean build` 803 of 803 tests passing (778 before Step 28). Failure checks: without the assignment condition in the query, the three access tests fail (200 instead of 404); without the follow-ups' batch, the workspace query test fails (9 statements). Both restored.
  - After the commit: the developer restarted the backend. Live check through Vite on 2026-12-22 with three temporary users (HR and two interviewers) and the seeded candidates and templates: 22 of 22 passed (18 in the first run, of which 2 failed because the check script sent a stale version; both rerun with the right version and passed, 4 checks). Covered: the list with only the caller's scheduled interviews, soonest first, without drafts or other interviewers' interviews; candidate's name only and interviewers by name; the workspace with the full content of every copied question (text, expected answer, five rubric levels) in the same order and competencies as HR's view, without personal data; an unassigned interview answered exactly like an unknown ID (404); a draft 404; `status=DRAFT` 400; HR without INTERVIEWER 403 on the workspace; an interviewer 403 on HR's details, and HR's details still without content; an interviewer removed by HR losing access at once while the other keeps it; an interview in progress listed under its status and readable; a cancelled one hidden. The four interviews and the three users were deleted afterwards and checked (0 left).
- Step 29 (interview development seed, INT-08), commit `23e343d` ("interview template"), committed by the developer on 2026-12-22 together with the Step 28 backlog update (`1d5109b` before it). Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Decisions I19-I24 approved by the developer on 2026-12-22.
  - Changeset `014-seed-interviews.yaml` (context `seed`, local profile only), included after 013: the three interviewers and their role, five interviews, their interviewers, and the copies of competencies, questions and follow-ups (I19-I22). No Java change.
  - Tests: `DevelopmentSeedTests` +6, `InterviewSeedPreconditionTests` (new, 4), `BackendApplicationTests` extended (I24). The seed's rollback runs in the general Liquibase rollback check of `DevelopmentSeedTests` and in each precondition test.
  - Review: APPROVED WITH COMMENTS, no high findings. Fixed: M1 the preconditions now also skip the seed when a template was changed in the last 121 hours, has a question outside its competencies, or an application is too recent (I22), and the interviews are created a fixed number of hours ago; L2 the in-progress interview and the draft no longer share a creation time; tests added for the skip path, fixed counts, a refused login and every seed outside the seed context; the skip message and I22 now state what is checked. L1 confirmed without change (the template stores the order as 0, 1, 2 …); L3 and L4 kept (the hash is a random value's, the seed runs only in the local profile, now tested for all seeds).
  - Checks after the fixes: `gradlew clean build` 813 of 813 tests passing (803 before Step 29). Failure checks: without the recency precondition the seed runs instead of being skipped; without the competency precondition the deferred foreign key fails the migration; both restored. All five preconditions evaluated on the developer's database: they hold, so the seed runs at the next restart.
  - Earlier checks (before the review): `gradlew clean build` 808 of 808 tests passing (803 before). Failure checks: the completed interview at version 2, and the copied question text and expected answer swapped, make three seed tests fail (the listing, the copy comparison with 24 differing rows, the rules); restored. The first run also showed that the interviews' IDs followed the join order rather than the creation times; the changeset now inserts in creation order and a test checks it.
  - After the commit: the developer restarted the backend; changeset 014 was EXECUTED at 10:13:45 on 2026-12-22. Checked by Claude in the developer's database: the five interviews (IDs 7-11; 1-6 went to the live checks of Steps 27 and 28) with statuses COMPLETED, SCHEDULED, CANCELLED, IN_PROGRESS, DRAFT, versions 3, 1, 1, 2, 0, IDs in creation order and the interviewers as planned; the three interviewers (Sofia Marin inactive, version 1; all with a password change required and the INTERVIEWER role); 24 competencies, 24 questions and 26 follow-ups, each equal to the template's, competency's and question version's (no difference in either direction); template name, version and duration, dates and assignment times consistent. Through Vite with a temporary HR user: 8 of 8 passed (the list with the untimed interviews last, Sofia Marin flagged as no longer available, the details with 6 competencies and 6 questions and no content, interviewer options without the inactive user, the candidate filter, and the seeded draft refused when scheduled without a time, 409). The user was deleted afterwards; the seeded interviews are unchanged (versions checked).

- Step 30 (HR interview screens, INT-09), commit `2ac2763` ("interview template"), committed by the developer on 2026-12-22. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Decisions I25-I33 approved by the developer on 2026-12-22; INT-09 split as recommended (forms in Step 31 as INT-11, interviewer screens in Step 32).
  - New feature `features/interview`: `types.ts` (statuses, allowed changes, labels, tones, `isDay`, `startOfDay`, `schedulingIssues`), `api.ts` (list, details, status change, interviewer options), `InterviewListPage`, `InterviewDetailsPage`, `interview.module.css`. Routes `/interviews` and `/interviews/:id` in the HR route group; navigation item "Interviews" for HR. Candidate details: "View interviews" next to the applications (I26).
  - Tests: `Interview.test.tsx` (27 before the review, 31 after: access for HR and HR with another role, none for the other roles without requests; list order both ways with untimed last, filters and invalid address values, an interviewer who is no longer an option, days as instants with the end day included, an end day before the start day, the candidate filter and clearing it, a candidate without interviews, empty and error states; details with copied competencies and questions, a draft's missing items, schedule, start, complete and cancel with confirmations, final interviews, a refusal, a stale version, not found; `schedulingIssues`), and the candidate page's link (1 assertion). Failure checks: completing and cancelling without confirmation, Schedule always enabled, and the end day not included each make their tests fail (4 tests); restored.
  - Checks before the review: 391 frontend tests passing (364 before), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors. No backend change.
  - Review: APPROVED WITH COMMENTS, no high findings. Fixed:
    - M1 The test backend refused scheduling with the page's own `schedulingIssues`, so a mistake there passed every test. It now has the backend's rules written out (`requireReadyToSchedule`), and page tests cover a draft with a past time and one with an unavailable interviewer (Schedule disabled, reason given, nothing sent); the unit test covers a time just after now.
    - M2 The date test compared with `startOfDay` itself; it now also checks local midnight of the 4th and the 5th and that they are a day apart (23 to 25 hours across DST).
    - L3 The dialogs' buttons ("Go back", "Complete the interview", "Cancel the interview"; I29).
    - L4 `isDay` accepts years 1900-9998 only: `Date` reads years below 100 as 19xx, and the day after 9999-12-31 has a five-digit year. Tested.
    - L6 A comment says why the page keeps its own confirmation target (two confirmations) rather than the hook's `confirming` flag.
    - L7 A paging test: the page in the address is requested, and "Previous" loads the first page.
    - Docs: I31 named three tones; reworded.
    - Left as they are: L5 the time check on render (I29); the loading state and a change of `:id` are covered by the shared `useAsync` and `useStatusChange` tests.
  - Checks after the fixes: 395 frontend tests passing (391 before the fixes, 364 before Step 30), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors. Failure checks: `<` instead of `<=` for the passed time fails the unit test; ignoring unavailable interviewers fails the page and unit tests; dropping the year range fails the `isDay` test; each restored.
  - After the commit: the developer restarted the servers. Check by Claude through Vite on 2026-12-22 with a temporary HR user and two temporary interviewers, removed afterwards with the two temporary interviews: 38 of 38 passed. Covered: Vite serves the app at `/interviews`, `/interviews/8` and with `candidateId`; the requests the screens send against the seeded interviews: soonest first (7, 10, 8, then 9 and 11 without a time) and latest first (8, 10, 7, then 9 and 11); each status filter; Maria Jensen's and Emma Clarke's interviews with their names in the results; Sofia Marin flagged unavailable in the list and absent from the interviewer options; the interviewer filter for Jonas Berg, Priya Nair and Sofia Marin (from the address); days as the browser sends them (local midnight as an instant, the end day included): today, today to three days ahead, the completed interview's day; the details with copied competencies and questions and no question content; 404 for an unknown interview; on temporary interviews: scheduling a draft without a time refused with the backend's reason, Schedule, a stale version, Start, Complete, a completed interview not cancellable, cancelling a draft; 403 for an interviewer on the list, details and interviewer options. The seeded interviews are unchanged (7:3, 8:1, 9:1, 10:2, 11:0).
  - Browser check by the developer recommended (HR; the seeded interviews cover every status).

- Step 31 (HR interview forms, INT-11), commit `5ed3eea` ("interviews"), committed by the developer on 2026-12-22. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Decisions I34-I42 approved by the developer on 2026-12-22.
  - `features/interview`: types and helpers (`TemplateOption`, request types, `isEditable`, `toLocalInput`, `fromLocalInput`, `timeToSend`, `timeErrors`, `interviewerErrors`, `formField`), API calls (create, update, interviewers, template options, candidate), components `useInterviewForm`, `FormFrame`, `TimeFields`, `InterviewerPicker`, pages `InterviewCreatePage`, `InterviewEditPage`, `InterviewersPage`. Routes in the HR group; "Edit time" and "Change interviewers" on the details; "Schedule interview" on the candidate page (I35). `ConfirmDialog` unchanged since Step 30.
  - Tests: `InterviewForms.test.tsx` (25: access; creating with an instant, the duration following the template until typed, the interviewers; without time or interviewers; the browser's checks; the backend's field errors and refusal; an application on hold, one not the candidate's, no template; leaving with and without changes; edit links by status; saving time and duration; an unchanged passed time sent exactly; clearing the time of a draft but not of a scheduled interview; stale version; final interviews; interviewers with an unavailable one kept and removed, at least one and at most five, the backend's refusal, stale version, final interviews; local time conversion and the time checks), and the candidate page (1 new test, 1 extended). Failure checks: an unchanged time re-read from the field (2 tests fail), the duration ignoring a typed value (1), the unavailable interviewers not listed (3), "Schedule interview" for every open application (1, after adding the test with a new and an on-hold application); each restored.
  - Checks before the review: 421 frontend tests passing (395 before), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors. No backend change.
  - Review: APPROVED WITH COMMENTS, no high or medium findings. Fixed:
    - L1 `fromLocalInput` moved a time skipped by the clock change an hour on; it now refuses a value that does not read back the same (also 31 February), and the form says why (I37).
    - L2 Tests for clock changes in fixed time zones (Copenhagen forward and back, New York forward, through `vi.stubEnv('TZ')`); the whole suite also passes with `TZ` set to America/New_York and Asia/Kolkata.
    - L3 The schedule page uses the candidate only when it is the one in the address, and the form is keyed by the application.
    - L4 Comments in both places point to the other copy of the "new or in process" rule.
    - L6 Save waits until the interviewer options have loaded (`FormFrame` `submitDisabled`).
    - L7 Tests added: the candidate cannot be loaded; the interviewer options cannot be loaded (Save disabled, in both forms); every interviewer removed from a draft.
    - Left as they are: L5 the schedule page loads the full candidate record, contact details included, though it reads only the name and the applications (HR only; a smaller endpoint would be a later optimisation, noted in `api.ts`); L8 the test backend compares times as strings, stricter than the backend, so it hides nothing.
  - Checks after the fixes: 433 frontend tests passing (421 before the fixes, 395 before Step 31), also with `TZ=America/New_York` and `TZ=Asia/Kolkata`; `npm run build` passing; `npm run lint:docker` 0 warnings and 0 errors. Failure check: without the read-back check, the clock-change and 31 February tests fail (4 tests); restored.
  - After the commit: the developer restarted the servers. Check by Claude through Vite on 2026-12-22 with a temporary HR user and two temporary interviewers, removed afterwards with the temporary interviews: 33 of 33 passed (31 in the first run, whose one failure was the check's own expectation: the backend checks the request's format before its rules, so a request with a past time, a 10-minute duration and an unavailable interviewer names only the duration; rerun as three requests, each refused on its own field). Covered: Vite serves the three form addresses; the candidate as the schedule page reads it; the role's two templates with durations; the interviewer options (Sofia Marin absent); creating a draft with the instant the browser sends for a local time (read back as the same local time), a typed duration and two interviewers; a draft without time or interviewers; an application on hold refused with the reason; a past time, a short duration, an unavailable interviewer (`interviewerIds[1]`) and six interviewers refused on their fields; editing time and duration, a stale version, a scheduled interview keeping a time, a completed one not changeable, a draft without a time; a time that has passed (moved back in the database, with seconds): refused when re-read from the minute field, accepted when sent exactly (I37); a scheduled interview keeping an interviewer; a deactivated interviewer flagged and absent from the options, kept while ticked, removed, then refused when added again (`interviewerIds[2]`); a draft without interviewers; a stale version on the interviewers; 403 for an interviewer creating an interview or reading the candidate. The seeded interviews are unchanged (7:3, 8:1, 9:1, 10:2, 11:0).
  - Browser check by the developer recommended (HR: schedule from Emma Clarke's new application or Maria Jensen's application in process).

- Step 32 (interviewer screens, INT-10), commit `d924c47` ("interviews"), committed by the developer on 2026-12-22. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). Decisions I43-I51 approved by the developer on 2026-12-22.
  - `features/interview`: types (`ASSIGNED_STATUSES`, `InterviewerName`, `AssignedInterview`, `AssignedInterviewQuery`, `WorkspaceQuestion`, `InterviewWorkspace`, `questionsByCompetency`, `questionAnchor`), API calls `listAssignedInterviews` and `getWorkspace`, `MyInterviewsPage`, `InterviewWorkspacePage`, component `WorkspaceQuestionView`, styles for the questions, the contents and the confidentiality note. Routes in a new INTERVIEWER group; navigation item "My interviews".
  - Tests: `InterviewWorkspace.test.tsx` (20) with `workspaceTestBackend.ts` (I50). Failure checks: questions not grouped (3 tests fail), a 404 shown as a plain error (4), HR let into the route group (1); each restored. Lint found a helper exported from a component file (`questionAnchor`); moved to `types.ts`.
  - Checks before the review: 453 frontend tests passing (433 before), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors. No backend change.
  - Review: APPROVED WITH COMMENTS, no high or medium findings. Fixed:
    - L1 A competency without questions showed an empty list in the contents; it now says "(no questions)". Tested (with the empty list back, the test fails; restored).
    - L2 The workspace is hidden while its request has failed, so it never shows next to an error.
    - L3 The not-found message keeps its own words (I48); a comment says why, and it now has the error style.
    - L4 A comment notes that the rubric always has five levels (required by the database).
    - L5 Tests added: paging in "My interviews"; a question of an unlisted competency under "Other questions" on the page; the workspace by direct address for a user with HR and INTERVIEWER.
    - L7 A comment explains the cast draft and cancelled fixtures of the test backend.
    - Left as they are: L6 the confidentiality note is plain text, not an alert (an alert would be read out on every visit).
  - Checks after the fixes: 456 frontend tests passing (453 before the fixes, 433 before Step 32; `InterviewWorkspace.test.tsx` 23), `npm run build` passing, `npm run lint:docker` 0 warnings and 0 errors.
  - After the commit: the developer restarted the servers. Check by Claude through Vite on 2026-12-22 with a temporary HR user, two temporary interviewers and six temporary interviews (scheduled, in progress, completed, draft and cancelled for the first interviewer; scheduled for the second only), all removed afterwards: 28 of 28 passed (the script's final total line failed on its own arithmetic after the 28 results were printed; every check passed). Covered: Vite serves the two addresses; "My interviews" soonest and latest first with only the scheduled, started and completed interviews of the user; each status filter; a draft status refused; candidate and interviewers by name only in the list and the workspace; the workspace's questions with every content field, five rubric levels and filled texts, every question in a listed competency, competencies and questions in HR's order (six competencies, one question each); a completed interview viewable; 404 alike for a draft, a cancelled, an unassigned and an unknown interview; 403 for HR without the role on both endpoints; an interviewer removed by HR loses the workspace and the list entry at once; the other interviewer sees theirs. The seeded interviews were left as found (7:3, 8:1, 9:1, 10:2; 11 at IN_PROGRESS version 4 after the developer's own browser check).
  - The developer's interviewer role (I49): INTERVIEWER added to the developer's account in the local database on 2026-12-22, in one transaction as `UserService.replaceRoles` does (role added, version 1 to 2, `updated_at`); roles now HR, INTERVIEWER, TECHNICAL_ADMIN. Checked: the account is offered in `GET /interviews/interviewer-options` (with a temporary HR user, removed afterwards). The role is read from the database on every request; the navigation shows "My interviews" after the next login or token refresh.
  - Browser check by the developer recommended: as HR, add yourself to an interview with "Change interviewers" (for example Maria Jensen's scheduled one), then open "My interviews".

- Step 33 (interviewer's evaluation backend, EVA-02 and EVA-03), commit `6b93b1e` ("interviews"), committed by the developer on 2026-12-22. Reviewed (APPROVED WITH COMMENTS, items fixed before the commit). The commit before it, `3754255`, holds only the Step 32 live-check notes; on the first "committed and restarted" Step 33 was still uncommitted and 015 not applied, so the check waited.
  - Migration 015 (`015-create-evaluation-tables.yaml`): `evaluation` and `evaluation_score` (E1, E9), with rollback for the checks.
  - `interview` module: public `InterviewLookup` (`findAssigned`, `lockAssigned`, the latter `FOR SHARE` through `InterviewRepository.findAssignedForShareById`) and `AssignedInterviewReference` (ID, `started` for in progress or completed, competency IDs in order). The evaluation module sees nothing else of interviews.
  - New `evaluation` module: `Evaluation` (with `EvaluationScore` as an element collection), `EvaluationRepository`, `EvaluationService`, `EvaluationController` (`@InterviewerOnly`), requests and responses (E8).
  - Changed test: `InterviewSeedPreconditionTests` assumed changeset 014 is the last one; it now rolls back 014 together with the changesets after it and reads 014's own row. Needed because 015 follows the seed.
  - Tests: `EvaluationApiTests` 27, `EvaluationPersistenceTests` 16, `EvaluationTransactionTests` 2, `EvaluationOpenApiTests` 1. Failure checks (each restored and verified with `cmp`): reading the interview without the lock (1 failure), no completeness check (1), submitted evaluations changeable (2), any user's evaluation readable (1).
  - Checks before the review: `gradlew build` 859 of 859 tests passing (813 before Step 33). No frontend change.
  - Review: APPROVED WITH COMMENTS, no critical or high findings. Fixed:
    - M1 The cancellation lock was tested only for submitting; now for starting, saving and submitting.
    - M2 Two changes of the same evaluation: a test commits a scores-only save in between and expects the slower save or submit to get a stale-version 409 (confirms that score changes increment the version). Failure check: with the scores excluded from the version, 3 tests fail; restored.
    - L1 Saving the same content again keeps the version and writes nothing (as for other records), whatever the order of the scores and spaces around texts. Failure check: without it, 1 test fails; restored.
    - L2 `EvaluationResponse` and `EvaluationScoreResponse` leave the texts out of `toString`.
    - L3 `AssignedInterviewReference.openForEvaluation` renamed `started` (in progress or completed): the evaluation module decides what it allows.
    - L4 Scores are normalized and mapped in one step.
    - Tests added: a draft saved after the interview is completed; the rule refusing changes while the interview is scheduled. Already covered: an unknown recommendation (400), a change of a submitted evaluation with the current version (409).
    - No change: L5 (the service strips texts before the database's `btrim` checks, which can therefore never refuse its output).
  - Checks after the fixes: `gradlew build` 865 of 865 tests passing (859 before the fixes, 813 before Step 33; evaluation tests: API 29, persistence 16, transactions 6, OpenAPI 1).
  - After the commit: the developer restarted the backend; changesets `015-create-evaluation-table`, `015-add-evaluation-checks`, `015-create-evaluation-score-table` and `015-add-evaluation-score-checks` EXECUTED at 16:27:17. Check by Claude through Vite on 2026-12-22 with a temporary HR user, two temporary interviewers and four temporary interviews (in progress with both, scheduled, in progress then cancelled, draft), all removed afterwards with their evaluations: 32 of 32 passed. The first run was 31 of 32: the script expected PostgreSQL's boolean as `t` where the text cast gives `true`; corrected and rerun in full on fresh data. Covered: 204 before starting; start (empty draft listing the workspace's competencies in order); a second start, a scheduled interview (409); a draft and an unknown interview (404); another interviewer's evaluation not readable or savable (404) and theirs 204; HR without the role 403 on start, mine and get; score 6 and a competency not of the interview (400 on the field); an incomplete draft saved with the feedback trimmed; the same content keeping the version; a stale version (409 stale-version); an incomplete submit naming what is missing (409); submitting after HR completed the interview, which stayed completed; submitted final (save and submit 409) and still readable; the other interviewer starting their own; a cancelled interview's evaluation 404 for reading and saving and kept unchanged in the database; the database row (interviewer, status, recommendation, submission time, one score row per competency). The seeded interviews were left as found (7:3, 8:2 after the developer's browser change, 9:1, 10:2, 11:4); no evaluations or temporary users remain.

- Step 34 (HR's evaluations and scoring, EVA-04), not yet committed; reviewed (APPROVED WITH COMMENTS, items fixed).
  - `interview` module: `InterviewLookup.find` and `ScoredInterviewReference` (interviewer IDs, copied competencies with weights and thresholds; no question content).
  - `evaluation` module: `EvaluationScoring` (plain calculation, exact fractions with `BigInteger`, rounded once), `EvaluationResultsService`, `EvaluationResultsController` (`@HrOnly`, `GET /interviews/{interviewId}/evaluations`), responses (`EvaluationResultsResponse`, `CompetencyResultResponse`, `SubmittedEvaluationResponse`, `InterviewerProgressResponse`, `EvaluatorResponse`, `EvaluationProgress`), `EvaluationRepository.findByInterviewId` (scores in the same query). `EvaluatorResponse` rather than `InterviewerNameResponse`, which the interview module already uses as an OpenAPI schema name.
  - Tests: `EvaluationScoringTests` 14, `EvaluationResultsApiTests` 9, one bounded-query test (5 statements for 4 interviewers), the OpenAPI test extended. A weak rounding test was replaced during implementation by one where rounding the means first gives a different result (1.34 instead of 1.33).
  - Failure checks (each restored and verified with `cmp`): the overall score from rounded means (1 failure), a disagreement gap of 3 (2), drafts scored (3, after Alan's draft in the API tests was made fully scored; first only the query-count test caught it), every threshold met (2). One restore failed because of a shell variable set only for one command; the changed file was restored from the backup and checked, and the build it had started was stopped and run again.
  - Checks before the review: `gradlew build` 889 of 889 tests passing (865 before Step 34).
  - Review: APPROVED WITH COMMENTS, no high or medium findings. Fixed:
    - L1 The `EvaluationController` Javadoc pointed to HR's view as future work; it now names `EvaluationResultsController`.
    - L2 The threshold is checked on the exact mean, so a mean just under the minimum is not met even when it displays as the minimum; documented in `CompetencyResultResponse` and S3, and tested (299 scores of 3 and one of 2: 3.00 displayed, not met). Failure check: comparing with the rounded mean, the test fails; restored.
    - L3 Each submitted evaluation's scores are collected once.
    - Tests added: a mean exactly at the minimum and just below; no overall score without competencies; an interview with only a draft (in progress, no results); one interview's results ignoring another interview's submitted evaluation.
    - No change: L4 a missing assigned user gives a 500 (unreachable: assignment checks the users; kept as an invariant); L5 the Step 33 live-check notes were already committed by the developer in `dbc0deb`, so they were not in the diff.
  - Checks after the fixes: `gradlew build` 894 of 894 tests passing (889 before the fixes, 865 before Step 34; `EvaluationScoringTests` 17, `EvaluationResultsApiTests` 11).

## 4. Current work

- Local administrator: after each new or reset database, the first administrator is created again from `TECHGAUGE_ADMIN_EMAIL` and `TECHGAUGE_ADMIN_PASSWORD` with a temporary password, so the first login asks for a new password (SEC design).
  - Checked on 2026-12-20, when the developer was asked to change the password at every login. The developer's administrator still had `must_change_password = true` and version 0: no change had been saved in the reset database, so the login kept the temporary password and kept asking.
  - The change itself works: a temporary user changed its password through `PUT /api/v1/me/password` via Vite, the flag was cleared, and the next login did not ask. The user was removed afterwards.
- FRN-05 is complete (Step 13, `0270cea`); the developer's check with two browser tabs (§3, Step 13 entry) is still recommended.
- Open decision: Q-08 (should the backend refuse a question version with unchanged content).
- Local setup (done on 2026-12-20): `.env` sets `TECHGAUGE_JWT_SECRET`, `TECHGAUGE_ADMIN_EMAIL` and `TECHGAUGE_ADMIN_PASSWORD`, and points at the developer's local PostgreSQL (port 5432) instead of the Compose database (5433). The administrator password is read only when no active administrator exists, for example after a database reset.

## 5. Blocked

Nothing is blocked. SEC-02 to SEC-07 were blocked by the OIDC provider choice until 2026-12-18; the approach is now decided (own accounts).

## 6. Missing tasks (required by the documentation, absent from the roadmap)

- DBI-04: credential rotation after the secret exposure.
- SEC-09: a per-endpoint authorization test matrix, which the roadmap mentions only generally.
- Migration policy: migrations 001 to 005 are executed on the shared database and immutable, so every schema change adds a new migration.
- OpenAPI documentation check for each new module (Definition of Done requires updated API docs). Swagger UI is `local` profile only.
- CI pipeline (Phase 10) must include the Docker-dependent Testcontainers build.

## 7. Roadmap changes (applied to `development-roadmap.md` on 2026-12-18)

1. Section 18: changed "Seniority levels | Backend implemented, awaiting review" to "Backend done, commit 2f04c21, 115 tests passing". Add rows for common API building blocks and Step 2 and 3 decisions.
2. Section 18: change "Root Git repository | In progress / verify" to done (repository exists with pushed history).
3. Phase 3: split into Steps 1-3 backend (seniority, competencies, roles) and add the lookup contracts as an explicit task.
4. Phase 3 backend tasks: add the approved engineering role rules (weights, scores, version check).
5. Phase 10: add database password rotation and a `.claude/agents` commit policy.
6. Section 16 timeline: added a "User management" row marked "To be estimated"; no estimate has been agreed yet.
7. Section 18 (2026-12-18): engineering roles row set to "Backend done, commit f2f16c9, 267 tests passing"; competencies row now names commit f42240c.
8. Step 4 (2026-12-18): Section 18 gained a question bank row after the engineering roles row. Design documents updated to match the implementation: `database-design.md` §6.1-6.3 (`current_version_number` instead of `current_version_id`, `created_by` deferred to user management, five rubric columns, follow-up table, status transitions) and `api-design.md` §5.6 (rules, `seniorityLevelId` filter, operations) and §5.3 (`displayOrder` in seniority level references).
9. After Step 4 was committed (2026-12-18): Section 18 question bank row set to "Backend done, commits 16954f6 and a63c742, 349 tests passing, migration 004 applied"; Phase 4 backend tasks now name the delivering step and point to D1-D12.
10. Authentication decision (2026-12-18): Phase 2 tasks rewritten for own accounts with JWT access tokens and refresh tokens (Steps 5 and 6) instead of OIDC; the dependency note on the identity provider replaced; Section 18 authentication row updated.
11. Step 5 (2026-12-18): Section 18 gained a user management row. After the Step 5 review: Phase 3 frontend note and the Section 16 estimate note no longer refer to OIDC; `requirements.md` §4.1 and §9 updated (provider and multiple roles resolved); `CLAUDE.md` §5 describes the approved authentication approach (developer's request). Design documents updated: `api-design.md` §5.1 (authentication decision) and §5.2 (implemented user endpoints and rules), §12; `database-design.md` §4.1-4.3 (`app_user`, no ROLE table, `app_user_role`); `architecture.md` §10 and the technology table (authentication approach), §16 (identity provider removed from open decisions).

## 8. Open questions

- Q-01: Resolved on 2026-12-18: no external identity provider. TechGauge manages its own accounts with email and password, and issues JWT access tokens and refresh tokens (SEC section). SSO can replace the login later (D16).
- Q-02: Resolved on 2026-12-19: React Router 8 (FRN-01 D1); hand-written API types for now, generated types reconsidered for FRN-04 (D3).
- Q-03: Resolved on 2026-12-18: the exposed password is for local development only; accepted risk (DBI-04).
- Q-04: Should `.claude/agents/*` be committed? (the reviewer agent already is)
- Q-05: Adopt JSpecify `@NullMarked` package-wide? (optional, low)
- Q-06: Resolved on 2026-12-18: yes, a user has one to four application roles.
- Q-07: Resolved on 2026-12-18: Step 2 authorized, implemented and approved.
- Q-09: How long are candidates kept, and are they deleted or anonymised afterwards (`requirements.md` §9)? Needed for CAN-D before production use.
- Q-08: Should the backend refuse a question version whose content equals the current version (for example 409 "The content has not changed.")? Today `POST /questions/{id}/versions` accepts it and only the FRN-04 Step 12 screen prevents it (comparing the trimmed content that would be sent). (low; a backend change with a test, no migration)

## 9. Recommended next ticket

Phase 7 (INT) is complete (Steps 27-32). Phase 8 (EVA, E1-E11, Steps 33-37): Step 33 is done (`6b93b1e`, checked live). Step 34, HR's evaluations and scoring (EVA-04, S1-S8), is implemented and reviewed, the review items fixed: commit, then the live check. Then Step 35, the evaluation seed (EVA-05). A browser check of the interview screens (Steps 30-32) by the developer is still recommended. The decisions on Q-08 and Q-09 can be taken at any time; Q-09 (candidate retention) is needed before production use.
