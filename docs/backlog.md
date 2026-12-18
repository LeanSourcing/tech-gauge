# TechGauge – Backlog

**Last synchronized:** 2026-12-18, against commit `59a5495` plus the Step 2 (competencies) changes, approved by the developer for commit on 2026-12-18.
**Source of truth:** the code, migrations and tests. `docs/development-roadmap.md` defines phases; this file defines tickets.

Status values: 🟢 `Done` (committed, reviewed and approved by the developer), `In Review` (committed and built, awaiting developer approval), `In Progress` (uncommitted work), 🔵 `Ready` (all dependencies met), 🟡 `Planned` (dependencies not met), 🔴 `Blocked`, ⚪ `Deferred`.

Priority values: Critical, High, Medium, Low.

---

## 1. Overall progress

| Phase | Chapter | State |
|---|---|---|
| 0 | FND – Foundation | Backend and frontend skeletons exist. Frontend is the Vite template only. |
| 1 | DBI – Database and infrastructure | Implemented (PostgreSQL, Liquibase, Testcontainers). Migrations 001 (seniority levels) and 002 (competencies). |
| 2 | SEC – Authentication and authorization | Deny-by-default baseline only. OIDC provider not chosen. User management not started. |
| 3 | SEN, COM, ROL | Seniority backend Done. Competencies backend Done. Engineering roles not started. Frontend deferred. |
| 4-11 | QBK, TPL, CAN, INT, EVA, RPT, AUD, AI | Not started. |

Step 1 (commit `2f04c21`) is committed and pushed. Evidence: `gradlew clean build` reported 115 of 115 tests passed and 0 skipped, and the independent reviewer verdict was APPROVED. The developer approved Step 1 on 2026-12-18, so those tickets are `Done`. This build and review evidence was supplied by the coordinator. The planner did not run builds.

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
| DBI-02 | Liquibase master changelog, `ddl-auto=validate` | Critical | 🟢 Done | `db.changelog-master.yaml` includes migrations 001 and 002. |
| DBI-03 | Testcontainers integration test base | Critical | 🟢 Done | `TestcontainersConfiguration`. Persistence and concurrency tests use it. |
| DBI-04 | Rotate the database password exposed in commit `b4b76ae` | High | 🟢 Done | Closed by the developer on 2026-12-18 as an accepted risk: the password belongs to the local development database only and is not used elsewhere. It was not rotated and remains in Git history. Current files contain no credentials. |

### SEC – Authentication, authorization and users (Phase 2)

| ID | Title | Priority | Status | Dependencies | Notes |
|---|---|---|---|---|---|
| SEC-01 | Spring Security deny-by-default baseline and problem responses | Critical | 🟢 Done | none | `SecurityConfig`, `SecurityProblemHandler`, `AnyApplicationRole`, `TechnicalAdminOnly`. Tests: `SecurityConfigTests`, `SecurityProblemHandlerTests`. |
| SEC-02 | Select identity provider and authentication approach | Critical | 🔴 Blocked | none | Decision needed from the developer (Q-01). |
| SEC-03 | OIDC/SSO integration (resource server or login flow, token handling) | Critical | 🔴 Blocked | SEC-02 | No temporary authentication or bypass is allowed. |
| SEC-04 | Anonymous callers get 401, not 403, when method security denies access | High | 🔴 Blocked | SEC-03 | Roadmap Phase 2 task. See `SecurityConfig`. |
| SEC-05 | Current-user context, `GET /me`, `GET /me/permissions` | High | 🔴 Blocked | SEC-03 | |
| SEC-06 | User persistence, activation and deactivation (migration, API, tests) | High | 🔴 Blocked | SEC-03 | Depends on the "multiple roles per user" decision (Q-06). |
| SEC-07 | Application role assignment (`PUT /users/{id}/roles`) | High | 🔴 Blocked | SEC-06 | |
| SEC-08 | User management screens | Medium | ⚪ Deferred | SEC-07, FRN-01 | |
| SEC-09 | Authorization test matrix for all roles on all implemented endpoints | High | 🟡 Planned | SEC-03 | Grows with each module. |

### SEN – Seniority levels (Phase 3)

| ID | Title | Priority | Status | Evidence |
|---|---|---|---|---|
| SEN-01 | Migration 001 `seniority_level` table | Critical | 🟢 Done | `001-create-seniority-level-table.yaml`. Never modify it. |
| SEN-02 | Entity, repository, service, DTOs | Critical | 🟢 Done | `seniority/SeniorityLevel*`, `Create/UpdateSeniorityLevelRequest`. |
| SEN-03 | REST API (list, get, create, PUT, PATCH status) with validation and role rules | Critical | 🟢 Done | `SeniorityLevelController`. Tests: `SeniorityLevelApiTests` (30 test methods). |
| SEN-04 | Persistence and concurrency tests (optimistic locking) | High | 🟢 Done | `SeniorityLevelPersistenceTests`, `SeniorityLevelConcurrencyTests`, `SeniorityLevelServiceTests`. |
| SEN-05 | Public `SeniorityLevelLookup` contract for engineeringrole | High | 🟢 Done | `SeniorityLevelLookup`, `SeniorityLevelReference`, `SeniorityLevelLookupService` (ROL-01). |
| SEN-06 | Seniority screens | Medium | ⚪ Deferred | Frontend deferred. |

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
| COM-07 | Competency screens | Medium | ⚪ Deferred | FRN-01 | |

### ROL – Engineering roles (Phase 3, Step 3)

Status: ROL-01 to ROL-07 implemented on 2026-12-18, awaiting developer review. Implementation choices: names unique among active roles, ignoring case (as for competencies); name 100, description 2000; at most 50 competencies per role; `engineering_role_competency` uses the composite key (role, competency) instead of an `id` column; display order is the list order. Decisions: migration 003; one seniority level per role; each competency at most once per role; weights are whole percentages 1-100, total never above 100 and exactly 100 for an active role; new roles start inactive; `minimumScore` is optional and only for mandatory competencies; `expectedScore` is optional and at least `minimumScore`; both scores are 1-5; default duration 15-480 minutes; replacing the competency set checks and increments the role version in the same transaction; inactive competencies or levels cannot be newly selected, but existing uses continue and are flagged; `GET /engineering-roles/{id}/competencies` is dropped (details include competencies).

| ID | Title | Priority | Status | Dependencies |
|---|---|---|---|---|
| ROL-01 | `SeniorityLevelLookup` and `CompetencyLookup` public contracts | Critical | 🟢 Done | SEN-02, COM-03 |
| ROL-02 | Migration 003 `engineering_role` and `engineering_role_competency` (unique role+competency, FKs, indexes, check constraints) | Critical | 🟢 Done | COM-01, SEN-01 |
| ROL-03 | Entities and repositories | Critical | 🟢 Done | ROL-02 |
| ROL-04 | Role service: create (inactive), update, status change, activation rule (weights total 100) | Critical | 🟢 Done | ROL-01, ROL-03 |
| ROL-05 | Competency set replacement (`PUT /engineering-roles/{id}/competencies`) with version check and increment, weight and score validation, inactive-reference rule and flagging | Critical | 🟢 Done | ROL-04 |
| ROL-06 | Role REST API, DTOs, role-based access | Critical | 🟢 Done | ROL-05 |
| ROL-07 | Role tests: weights (boundaries, over 100, activation), scores, duplicates, version conflicts, inactive references, authorization | Critical | 🟢 Done | ROL-06 |
| ROL-08 | Role and competency screens (frontend) | Medium | ⚪ Deferred | FRN-01 |

### FRN – Frontend (Phases 3-9)

| ID | Title | Priority | Status | Notes |
|---|---|---|---|---|
| FRN-01 | Decide approach: mock API or wait for OIDC; react-router decision; feature folder structure | High | ⚪ Deferred | Decided after the backend modules are done. No temporary authentication. |
| FRN-02 | API client layer, shared UI (loading, error, empty states, pagination) | High | ⚪ Deferred | FRN-01 |
| FRN-03 | Frontend screens for seniority, competencies and roles | Medium | ⚪ Deferred | FRN-02, backend Steps 1-3 |

### Later chapters (not started)

Ticket breakdown happens when the chapter is the next to start.

| Chapter | Phase | Priority | Notes |
|---|---|---|---|
| QBK – Question bank | 4 | High | Versioning and rubric access restrictions. Depends on COM. |
| TPL – Interview templates | 5 | High | Depends on QBK and ROL. |
| CAN – Candidates | 6 | High | Open decisions: mandatory fields, retention period. |
| INT – Interviews | 7 | Critical | Transactional snapshots. Depends on TPL, CAN, SEC-06. |
| EVA – Evaluation and scoring | 8 | Critical | Open decisions: corrections, edits to submitted evaluations. |
| RPT – Reporting | 9 | High | Open decisions: PDF format, HR visibility. |
| AUD – Audit and production readiness | 10 | Critical | Audit logging deferred by decision. Docker, CI/CD, end-to-end tests. |
| AI | 11 | Future | Out of MVP. |

---

## 3. Completed work

Step 1 (commit `2f04c21`) was approved by the developer on 2026-12-18: FND-01 to 03, FND-05, DBI-01 to 03, SEC-01 and SEN-01 to 04. Built with 115 of 115 tests passing.

## 4. Current work

- No product work is uncommitted.
- Uncommitted: `.claude/agents/techgauge-planner.md` (agent definition, not product work). `docs/backlog.md` is staged and was empty before this synchronization.

## 5. Blocked

| Item | Reason |
|---|---|
| SEC-02 to SEC-07 | OIDC provider not chosen. |

## 6. Missing tasks (required by the documentation, absent from the roadmap)

- DBI-04: credential rotation after the secret exposure.
- SEC-09: a per-endpoint authorization test matrix, which the roadmap mentions only generally.
- Migration policy: record that migration 001 is shared and immutable, so every schema change adds a new migration.
- OpenAPI documentation check for each new module (Definition of Done requires updated API docs). Swagger UI is `local` profile only.
- CI pipeline (Phase 10) must include the Docker-dependent Testcontainers build.

## 7. Roadmap changes (applied to `development-roadmap.md` on 2026-12-18)

1. Section 18: changed "Seniority levels | Backend implemented, awaiting review" to "Backend done, commit 2f04c21, 115 tests passing". Add rows for common API building blocks and Step 2 and 3 decisions.
2. Section 18: change "Root Git repository | In progress / verify" to done (repository exists with pushed history).
3. Phase 3: split into Steps 1-3 backend (seniority, competencies, roles) and add the lookup contracts as an explicit task.
4. Phase 3 backend tasks: add the approved engineering role rules (weights, scores, version check).
5. Phase 10: add database password rotation and a `.claude/agents` commit policy.
6. Section 16 timeline: added a "User management" row marked "To be estimated"; no estimate has been agreed yet.

## 8. Open questions

- Q-01: Which OIDC/SSO provider? (blocks SEC-02 and later)
- Q-02: Mock API or wait for OIDC for frontend work, and react-router? (decided after backend modules)
- Q-03: Resolved on 2026-12-18: the exposed password is for local development only; accepted risk (DBI-04).
- Q-04: Should `.claude/agents/*` be committed? (the reviewer agent already is)
- Q-05: Adopt JSpecify `@NullMarked` package-wide? (optional, low)
- Q-06: Can users have multiple application roles? (affects SEC-06 and SEC-07)
- Q-07: Resolved on 2026-12-18: Step 2 authorized, implemented and approved.

## 9. Recommended next ticket

**Review of Step 3 (ROL-01 to ROL-07)**, then the developer's approval and commit.

- Migration 003 must not be applied to the shared Compose database until Step 3 is approved, because an executed migration can no longer be changed.
- After approval, Phase 4 (question bank) is next, per the roadmap.
