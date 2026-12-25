# TechGauge – Development Roadmap

**Document status:** Initial version 1.0  
**Development approach:** Incremental, AI-assisted development  
**Architecture:** Modular Monolith

---

## 1. Development Strategy

TechGauge will be developed incrementally, starting with a functional foundation and adding business capabilities module by module.

The development process uses Claude Code as an implementation assistant, with human review and approval of architectural and business decisions.

The primary development principles are:
- Implement one coherent feature at a time.
- Define acceptance criteria before implementation.
- Review implementation plans before significant changes.
- Write tests alongside functionality.
- Keep the application runnable throughout development.
- Commit completed features to Git.
- Avoid premature complexity.

The initial target is a functional MVP.

## 2. Development Phases Overview

| Phase | Description | Priority |
|---|---|---|
| 0 | Project foundation | Critical |
| 1 | Database and infrastructure | Critical |
| 2 | Authentication, authorization and user management | Critical |
| 3 | Competency, seniority and engineering role management | High |
| 4 | Question bank | High |
| 5 | Interview templates | High |
| 6 | Candidate management | High |
| 7 | Interview management | Critical |
| 8 | Evaluation and scoring | Critical |
| 9 | Reporting | High |
| 10 | Audit and production readiness | Critical |
| 11 | AI-assisted functionality | Future |

---

## 3. Phase 0 – Project Foundation

### Goal

Establish a working backend/frontend repository and development environment.

### Tasks

Backend:
- Create Spring Boot application.
- Configure Java 25.
- Configure Gradle.
- Configure application properties.
- Verify backend startup.
- Configure logging.
- Add Actuator.

Frontend:
- Create React application using Vite.
- Configure TypeScript.
- Verify frontend startup.
- Establish initial feature-based structure.

Repository:
- Create Git repository.
- Configure `.gitignore`.
- Add `README.md`.
- Add `CLAUDE.md`.
- Add initial documentation.
- Verify Claude Code can inspect the repository.

### Acceptance Criteria

- Backend builds successfully.
- Backend starts successfully.
- Frontend builds successfully.
- Frontend starts successfully.
- Both applications can run simultaneously.
- Git repository contains the project.
- No secrets are committed.

---

## 4. Phase 1 – Database and Infrastructure

### Goal

Establish PostgreSQL persistence and database migration management.

### Tasks

- Configure PostgreSQL.
- Configure Spring Data JPA.
- Configure Liquibase.
- Create master changelog.
- Define initial database conventions.
- Configure database connection through environment variables.
- Add database integration testing with Testcontainers.
- Verify schema validation.

### Acceptance Criteria

- Backend connects successfully to PostgreSQL.
- Liquibase applies migrations.
- Hibernate validates the schema.
- Database changes are version-controlled.
- Integration tests can use PostgreSQL.
- Application starts from a clean database.

---

## 5. Phase 2 – Authentication, Authorization and User Management

### Goal

Establish secure application access and manage application users.

### Tasks

Authentication approach (decided 2026-12-18): TechGauge manages its own accounts. Users log in with email and password; the backend issues a JWT access token (15 minutes, HS256) and a refresh token (8 hours, rotated, stored as a hash). No external identity provider. Users can have several application roles. Design decisions D1-D19 are in `backlog.md` under SEC.

- Configure Spring Security (done: deny-by-default baseline).
- Step 5 – Users: migration 005, user persistence, activation and deactivation, application role assignment, the last-administrator rule, the first administrator from environment variables, the user administration API, tests.
- Step 6 – Login: migration 006 (refresh tokens), login, refresh with rotation, logout, stateless configuration, current user (`GET /me`), password change, lockout after failed logins, immediate effect of deactivation and password changes, tests.
- Make sure anonymous callers still receive 401, not 403, when method security denies access (see `SecurityConfig`).
- Implement authorization tests with real tokens.
- User management screens (with the frontend).

Initial application roles:
- HR
- INTERVIEWER
- TECHNICAL_ADMIN
- HIRING_MANAGER

### Acceptance Criteria

- Protected endpoints reject unauthenticated requests.
- Authorized users can access permitted resources.
- Unauthorized users receive appropriate responses.
- Role-based authorization is tested.
- Sensitive information is protected.
- Frontend access restrictions are not treated as a substitute for backend security.
- Authorized administrators can view, activate and deactivate users and assign application roles.

**Note:** No temporary authentication or security bypass is introduced. Company SSO can replace the password login later without changing roles or authorization checks.

---

## 6. Phase 3 – Competency, Seniority and Engineering Role Management

### Goal

Create the foundation of the technical assessment framework.

### Backend Tasks

The backend is delivered in three steps. Each step includes its migration, tests and documentation updates and is reviewed and approved before the next one starts.

Step 1 – Shared API building blocks and seniority levels (done, commit `2f04c21`):
- Implement shared error handling (RFC 9457), pagination, search and text validation.
- Implement seniority levels (migration 001).
- Add unit, integration, persistence and authorization tests.

Step 2 – Competencies:
- Implement competency management (migration 002) with the fixed category list.
- Restrict the competency details endpoint, which includes the evaluation criteria, to Technical Administrators.
- Add unit, integration, persistence and authorization tests.

Step 3 – Engineering roles:
- Create the public `SeniorityLevelLookup` and `CompetencyLookup` contracts used by the engineering role module.
- Implement engineering role management (migration 003).
- Implement role-to-competency relationships with weights and mandatory competency thresholds.
- Implement the validation rules below.
- Add unit, integration, persistence and authorization tests.

Approved engineering role rules:
- Each engineering role has exactly one seniority level.
- Competencies are reusable; a competency can appear only once per role.
- Weights are whole percentages from 1 to 100. Their total can never exceed 100 and must equal 100 for an active role.
- New roles start inactive.
- `minimumScore` is the minimum acceptable assessment score. It is optional and allowed only for mandatory competencies.
- `expectedScore` is the expected proficiency for the role. It is optional and must not be lower than `minimumScore`.
- Both scores range from 1 to 5.
- The default interview duration is between 15 and 480 minutes.
- Replacing a role's competency set requires the current role version and increments it in the same transaction, so two updates based on the same version cannot both succeed.
- Inactive competencies and seniority levels cannot be newly selected; existing uses remain and are flagged.

### Frontend Tasks

Deferred to the first frontend slice, which starts after the Phase 4 backend and the login (Phase 2, Steps 5 and 6), so the screens use the real login.

- Create role listing.
- Create role details.
- Create and edit role forms.
- Create competency listing.
- Create and edit competency forms.
- Implement search and filtering.
- Add form validation and error handling.

### Acceptance Criteria

- Technical administrators can create, edit and deactivate competencies.
- Technical administrators can create engineering roles.
- Roles can be associated with competencies.
- Weights and thresholds are validated.
- Other modules can retrieve role and competency information through defined APIs.

---

## 7. Phase 4 – Question Bank Management

### Goal

Create a reusable and versioned technical question repository.

### Backend Tasks

- Implement question entity and persistence.
- Implement question versioning.
- Implement question CRUD APIs.
- Implement question lifecycle.
- Implement filtering and pagination.
- Implement expected answers and evaluation rubrics.
- Implement question validation.
- Add tests.

The backend was delivered as Step 4 (commits `16954f6` and `a63c742`). The approved design decisions (D1-D12) are listed in `backlog.md` under QBK.

### Frontend Tasks

- Create question bank listing.
- Create question details.
- Create question creation form.
- Create question editing form.
- Add filters for competency, seniority, difficulty and type.
- Display question versions.
- Add question status management.

### Acceptance Criteria

- Technical administrators can create questions.
- Questions can be associated with competencies.
- Questions support different question types.
- Expected answers and rubrics can be maintained.
- Meaningful content changes create new versions.
- Historical versions remain available.
- Questions can be searched and filtered.
- Only appropriate users can manage question content.

---

## 8. Phase 5 – Interview Template Management

The design decisions (D1-D9) and tickets (TPL-01 to TPL-11) are in `backlog.md` under TPL. The backend is Step 19; the seed and the screens followed as Steps 20-22. Phase 5 is complete (2026-12-21).

### Goal

Allow technical administrators to define reusable interview structures.

### Backend Tasks

- Implement interview templates.
- Implement template questions.
- Implement template competencies.
- Configure competency weights.
- Configure mandatory thresholds.
- Record the exact question version selected (templates themselves have no published versions: interviews keep their own copy; decided on 2026-12-20).
- Validate template configuration.
- Add tests.

### Frontend Tasks

- Create template listing.
- Create template details.
- Implement template creation.
- Implement question selection.
- Implement competency configuration.
- Configure weights and thresholds.
- Configure interview duration.
- Implement template activation (in place of publishing).

### Acceptance Criteria

- Technical administrators can create templates.
- Templates can target specific roles and seniority levels.
- Templates support question selection.
- Templates support competency weights.
- Templates support mandatory thresholds.
- Template versions can be identified.
- Published template configuration is protected from accidental modification.

---

## 9. Phase 6 – Candidate Management

The design decisions (C1-C9) and tickets (CAN-01 to CAN-08, CAN-D) are in `backlog.md` under CAN. Done: the backend (Step 23, `2e72ce6`), the seed (Step 24, `55b45be`), the candidate screens (Step 25, `9e98694`) and the application screens (Step 26, `6de5dac`). Deletion and retention (CAN-D) are deferred until Q-09 is decided.

### Goal

Allow HR to manage candidates participating in recruitment processes.

### Backend Tasks

- Implement candidate persistence.
- Implement candidate CRUD APIs.
- Implement candidate status.
- Implement candidate-position relationships if required.
- Add validation.
- Implement access restrictions.
- Add tests.

### Frontend Tasks

- Create candidate listing.
- Create candidate details.
- Create candidate registration form.
- Implement candidate editing.
- Implement search and filtering.
- Display candidate interview history.

### Acceptance Criteria

- HR can create candidates.
- HR can update candidate information.
- Candidates can be associated with target positions.
- Candidate information is protected.
- Authorized users can view candidate history.

---

## 10. Phase 7 – Interview Management

The design decisions (I1-I51) and tickets (INT-01 to INT-11) are in `backlog.md` under INT. Steps: 27 the backend for HR (done, `c0b7bdc`), 28 the interviewer backend (done, `c61f8e9`), 29 the seed (done, `23e343d`), 30 the HR list, details and status screens (done, `2ac2763`), 31 the HR interview forms (schedule, edit, interviewers; done, `5ed3eea`), 32 the interviewer screens (done, `d924c47`). Phase 7 is complete.

### Goal

Implement the central interview workflow.

### Backend Tasks

- Implement interview creation.
- Implement interview scheduling.
- Implement interviewer assignments.
- Implement interview lifecycle.
- Implement question snapshots.
- Implement competency snapshots.
- Implement transactional interview creation.
- Implement interview status transitions.
- Add integration tests.

### Frontend Tasks

- Create interview listing.
- Create interview creation wizard or form.
- Select candidate.
- Select role.
- Select interview template.
- Assign interviewers.
- Configure date and time.
- Display interview details.
- Display assigned questions.
- Implement interview status management.

### Acceptance Criteria

- HR can create an interview.
- HR can select an appropriate template.
- HR can assign interviewers.
- The system creates interview snapshots.
- Historical question content is preserved.
- Changes to the question bank do not affect existing interviews.
- Changes to templates do not affect existing interviews.
- Interview status transitions are validated.
- Interviewers can view their assigned interviews.

**Important:** Interview creation must be transactional. A partially created interview with missing snapshots or assignments must not be committed.

---

## 11. Phase 8 – Evaluation and Scoring

The design decisions (E1-E11) and tickets (EVA-01 to EVA-07) are in `backlog.md` under EVA. Steps: 33 the interviewer's evaluation backend (done, `6b93b1e`), 34 the HR backend with the scoring (done, `b04fa86`), 35 the seed (done), 36 the interviewer's evaluation form (done, `172b71a`), 37 the HR results (done, `4a8cb82`). Phase 8 is complete. Follow-ups: 38 the interviewer's workspace as steps with the scores next to the questions (EVA-08, W1-W10; done, `a99c85d`), 39 optional per-question scores and notes in the backend (EVA-09, Q1-Q10; migration 017, seed 018; done, `78776f5`), 40 their screens (EVA-10, R1-R10; done, `2452aa3`), 41 competency scores calculated from the question scores, backend (EVA-11, D1-D10; migration 019; done, `5aabeee`), 42 their screens (EVA-12, planned). Reporting (Phase 9) starts at Step 43.

### Goal

Allow interviewers to evaluate candidates consistently.

### Backend Tasks

- Implement individual evaluations.
- Implement competency scores.
- Implement evaluation feedback.
- Implement evaluation submission.
- Implement scoring calculations.
- Implement mandatory competency thresholds.
- Implement aggregated assessment views.
- Implement evaluation correction/audit rules.
- Add extensive tests.

### Frontend Tasks

- Create interviewer workspace.
- Display interview questions.
- Display evaluation criteria.
- Create competency scoring interface.
- Add feedback fields.
- Add strengths and weaknesses.
- Add overall recommendation.
- Implement evaluation submission.
- Display evaluation completion status.

### Acceptance Criteria

- Interviewers can submit individual evaluations.
- Each evaluation is associated with its interviewer.
- Scores are restricted to the defined range.
- Required competencies are validated.
- Weighted scores are calculated by the backend.
- Mandatory thresholds are checked independently.
- Individual assessments remain available.
- Conflicting assessments are visible.
- Submitted evaluations cannot be silently modified.

### Scoring Example

A role has three competencies:

| Competency | Score | Weight |
|---|---:|---:|
| Java | 4 | 40% |
| System Design | 3 | 40% |
| Database | 5 | 20% |

Calculation:

```text
Overall score =
(4 × 0.40) + (3 × 0.40) + (5 × 0.20)

Overall score = 3.8
```

If System Design has a mandatory minimum score of 4, the candidate does not meet that requirement even though the overall score is 3.8.

The application should show both results clearly.

---

## 12. Phase 9 – Reporting

Planned on 2026-12-23 (decisions P1-P9 and tickets RPT-01 to RPT-07 in `backlog.md` under RPT). Steps: 43 the report and the hiring managers' access (backend), 44 the screens, 45 the PDF export, 46 recording the final human hiring decision (backend; decisions H1-H10 of 2026-12-24), 47 its screens. Hiring managers read the reports of the interviews HR assigns them to. All five steps are done (the last, Step 47, `c900477`, on 2026-12-25): Phase 9 is complete.

### Goal

Provide structured candidate assessment reports.

### Backend Tasks

- Implement report aggregation.
- Calculate competency summaries.
- Include individual interviewer assessments.
- Include mandatory threshold results.
- Implement report API.
- Implement PDF generation.
- Add authorization tests.

### Frontend Tasks

- Create candidate report page.
- Display competency score summaries.
- Display individual interviewer feedback.
- Display strengths and weaknesses.
- Display threshold results.
- Display recommendations.
- Add PDF export.

### Acceptance Criteria

- Authorized users can view completed interview reports.
- Reports show competency-level results.
- Individual interviewer feedback is preserved.
- Mandatory threshold failures are visible.
- Overall scores are explained.
- PDF export produces a readable report.
- Unauthorized users cannot access confidential details.

---

## 13. Phase 10 – Audit and Production Readiness

Planned on 2026-12-25 (decisions A1-A10 and tickets AUD-04 to AUD-10 in `backlog.md` under AUD). The audit log first: 48 the foundation (migration 022, the `audit` module, the request ID) with the operations of users, candidates, interviews, evaluation submission and hiring decisions; 49 the technical administrator's catalogue and reads of expected answers; 50 reading the log; 51 its screens. Production readiness follows (AUD-10), broken down on 2026-12-25: 52 the logging policy and health checks (AUD-11, closing AUD-01); 53 packaging and configuration per environment (AUD-12); 54 backend CI (AUD-13); 55 database roles (AUD-09); 56 an end-to-end test of the workflow (AUD-14); 57 the security review and operations documents (AUD-15).

### Goal

Prepare the MVP for controlled internal use.

### Tasks

Security:
- Review authorization rules.
- Review sensitive information exposure.
- Review input validation.
- Review secrets management.
- Confirm that the database password committed in early Git history (commit `b4b76ae`) has been rotated.
- Decide whether Claude Code agent definitions (`.claude/agents/`) are committed to the repository. Settled: both are committed (noted on 2026-12-25).
- Review authentication integration.

Audit:
- Implement audit logging.
- Track important business changes.
- Track evaluation submissions and corrections.
- Restrict audit access.

Testing:
- Complete backend unit tests.
- Complete backend integration tests.
- Complete frontend component tests.
- Add end-to-end tests for critical workflows.
- Test error scenarios.

Operations:
- Configure Docker.
- Prepare application configuration by environment.
- Configure health checks.
- Review logging.
- Configure database backup requirements.
- Create every database with a UTF-8 linguistic locale such as `en_US.utf8`, which case-insensitive name uniqueness relies on (see database design, section 5.3).
- Prepare CI/CD.
- Perform user acceptance testing.

### Acceptance Criteria

- Critical workflows pass end-to-end tests.
- Authorization has been reviewed.
- Audit records are generated for important operations.
- Application can be built reproducibly.
- Deployment configuration is documented.
- Database migration and recovery procedures are documented.
- HR and technical interviewers can complete a pilot interview process.

---

## 14. Phase 11 – AI-Assisted Functionality

AI functionality is a future enhancement, not an MVP dependency.

Potential features:

### AI Question Generation
Generate draft questions based on competency descriptions and seniority.

### Expected Answer Generation
Suggest expected answers and evaluation rubrics.

### Interview Template Generation
Generate draft templates based on job descriptions.

### Interview Notes Summarization
Summarize interviewer notes into structured feedback.

### Report Assistance
Assist in preparing readable evaluation summaries.

### Quality and Safety Rules

- AI-generated content must be reviewed.
- AI must not independently score candidates.
- AI must not make hiring decisions.
- AI output must not override interviewer assessments.
- Sensitive candidate data must be protected.
- AI integrations must be evaluated for privacy, security and cost.

---

## 15. Development Workflow with Claude Code

Every feature should follow this workflow:

### Step 1 – Define the Feature

Describe:
- Business requirement.
- Expected behavior.
- User roles.
- Acceptance criteria.
- Relevant modules.

### Step 2 – Analyze Existing Code

Ask Claude to inspect:
- Relevant modules.
- Existing conventions.
- Database model.
- API contracts.
- Existing tests.

### Step 3 – Request an Implementation Plan

Claude should explain:
- Proposed changes.
- Classes and files.
- API endpoints.
- Database changes.
- Frontend components.
- Testing approach.
- Potential risks.

### Step 4 – Review and Approve

Review the proposal before implementation.

Do not allow major architectural changes without explicit approval.

### Step 5 – Implement Incrementally

Implement backend and frontend functionality in manageable steps.

Avoid implementing multiple unrelated features simultaneously.

### Step 6 – Verify

Run:
- Backend build.
- Backend tests.
- Frontend build.
- Frontend tests.
- Relevant integration tests.

Review generated code and database migrations.

### Step 7 – Commit

Commit completed functionality using meaningful Git commit messages.

Example:

```text
feat: add competency management
test: add competency service tests
fix: validate competency weights
```

---

## 16. Estimated Timeline

Initial planning estimate for one experienced developer using AI-assisted development full-time:

| Phase | Estimated effort |
|---|---:|
| Foundation and infrastructure | 3–4 days |
| Authentication and authorization (excluding user management) | 2–4 days |
| User management | To be estimated |
| Competencies and roles | 2–3 days |
| Question bank | 3–4 days |
| Interview templates | 2–3 days |
| Candidate management | 1–2 days |
| Interview management | 3–4 days |
| Evaluation and scoring | 3–4 days |
| Reporting | 2–3 days |
| Audit and production readiness | 3–5 days |

These are rough estimates, not commitments. They depend on requirement clarity, deployment infrastructure, testing depth and the quality of the initial technical content.

The initial MVP is expected to require approximately 4–6 weeks of focused development, potentially longer if external integrations or production requirements are complex.

Content creation and review for a substantial question bank should be estimated separately.

---

## 17. Definition of Done

A feature is considered complete only when:

- Business requirements are satisfied.
- Backend implementation is complete.
- Frontend implementation is complete where applicable.
- Authorization is enforced.
- Input validation is implemented.
- Relevant tests pass.
- Database migrations are included where needed.
- API documentation is updated.
- No unrelated functionality is broken.
- Code has been reviewed.
- Changes are committed to Git.

---

## 18. Current Development Status

Initial repository setup and application startup are the first milestones.

Update this section as development progresses.

| Item | Status |
|---|---|
| Root Git repository | Created and pushed |
| IntelliJ project | Created |
| Spring Boot backend | Created |
| React frontend | Created |
| PostgreSQL | Docker Compose on port 5433, verified |
| Liquibase | Enabled and verified |
| CLAUDE.md | Initial version prepared |
| Product documentation | Initial version prepared |
| Authentication | Done: own accounts with JWT access tokens and rotated refresh tokens, multiple roles per user (Steps 5 and 6) |
| Shared API building blocks (error handling, pagination, search, text validation) | Done, commit `2f04c21` |
| Seniority levels (Phase 3, Step 1) | Backend done, commit `2f04c21`, 115 tests passing |
| Competencies (Phase 3, Step 2) | Backend done, commit `f42240c`, approved 2026-12-18, migration 002 applied |
| Engineering roles (Phase 3, Step 3) | Backend done, commit `f2f16c9`, 267 tests passing, migration 003 applied |
| Question bank (Phase 4, Step 4) | Backend done, commits `16954f6` and `a63c742`, 349 tests passing, migration 004 applied |
| User management (Phase 2, Step 5) | Backend done, commit `4b4e4b5`, 442 tests passing, migration 005 applied |
| Login (Phase 2, Step 6) | Backend done, commit `14b87bb`, 485 tests passing, migration 006 applied |
| Frontend foundation (FRN-02, Step 7) | Done, commit `2b6a587`, 61 frontend tests passing |
| Admin screens (FRN-03, Steps 8-10) | Done: seniority levels `69f9f4c`, competencies `4406e52`, engineering roles `8d0c55e`; 131 frontend tests passing |
| Question bank screens (FRN-04, Steps 11 and 12) | Done: questions `b0ebba0`, content versions `53bc1de`; 200 frontend tests passing |
| Open tabs in step with logins and logouts (FRN-05, Step 13) | Done: `0270cea`; 223 frontend tests passing; two-tab browser check by the developer recommended |
| Development seed data (Step 14: seniority levels, competencies, engineering roles; migration 007, local profile only) | Done: `648966d` |
| Numeric identifiers instead of UUIDs (Step 15; migrations 001-007 edited in place, databases reset) | Done: `146853a`; reviewed and checked live; 491 backend and 240 frontend tests passing |
| Modern visual design (Step 16: Inter font, sidebar layout, design settings in `index.css`, status badges) | Done: `98dc590` and `3e52b21`; reviewed; 244 frontend tests passing; browser check by the developer recommended |
| Question bank seed data (Step 17: 18 questions, two per competency; migration 008, local profile only) | Done: `9305950`; reviewed; applied and checked in the local database; 495 backend tests passing |
| Questions on the competency details page (Step 18: the competency's questions, linked to the filtered question bank) | Done: `6de421e`; reviewed; 250 frontend tests passing; browser check by the developer recommended |
| Interview templates backend (Step 19: TPL-01 to TPL-08; migration 009) | Done: `6531858`; reviewed and checked live (25 of 25); 575 backend tests passing |
| Interview template seed (Step 20: TPL-09; migration 010, local only) | Done: `806b02d`; reviewed; checked in the developer's database (13 of 13); 580 backend tests passing |
| Interview template screens (Step 21: TPL-10; list, details, create, edit, status) | Done: `2ab26a6`; reviewed; 284 frontend tests passing; browser check by the developer recommended |
| Interview template editors (Step 22: TPL-11; competency set, question list and picker) | Done: `4cc0f0e`; reviewed; 315 frontend and 580 backend tests passing; browser check by the developer recommended |
| Candidates backend (Step 23: CAN-02 to CAN-05; migration 011) | Done: `2e72ce6`; reviewed and checked live (36 of 36); 674 backend tests passing |
| Candidate seed (Step 24: CAN-06; migration 012, local only) | Done: `55b45be`; reviewed; checked in the developer's database (17 of 17); 677 backend tests passing |
| Candidate screens (Step 25: CAN-07; list, details, create, edit) | Done: `9e98694`; reviewed; 344 frontend tests passing; browser check by the developer recommended |
| Application screens (Step 26: CAN-08; add, edit, status change) | Done: `6de5dac`; reviewed; 364 frontend tests passing; browser check by the developer recommended |
| Interviews backend for HR (Step 27: INT-02 to INT-06; migration 013) | Done: `c0b7bdc`; reviewed and checked live (22 of 22); 778 backend tests passing |
| Interviewer backend (Step 28: INT-07; assigned interviews and workspace) | Done: `c61f8e9`; reviewed and checked live (22 of 22); 803 backend tests passing |
| Interview seed (Step 29: INT-08; changeset 014, local only) | Done: `23e343d`; reviewed; checked in the developer's database (and 8 of 8 through the API); 813 backend tests passing |
| HR interview screens (Step 30: INT-09; list, details, status) | Done: `2ac2763`; reviewed and checked live (38 of 38); 395 frontend tests passing; browser check by the developer recommended |
| HR interview forms (Step 31: INT-11; schedule, edit time, interviewers) | Done: `5ed3eea`; reviewed and checked live (33 of 33); 433 frontend tests passing; browser check by the developer recommended |
| Interviewer screens (Step 32: INT-10; My interviews and the workspace) | Done: `d924c47`; reviewed and checked live (28 of 28); 456 frontend tests passing; browser check by the developer recommended |
| Interviewer's evaluation backend (Step 33: EVA-02, EVA-03; migration 015) | Done: `6b93b1e`; reviewed and checked live (32 of 32); 865 backend tests passing |
| HR's evaluations and scoring (Step 34: EVA-04) | Done: `b04fa86`; reviewed and checked live (15 of 15); 894 backend tests passing |
| Evaluation seed (Step 35: EVA-05; changeset 016, local only) | Done (`ad440bf`, review fixes `6378221`); 910 backend tests passing; checked live on 2026-12-22 (9 of 9) |
| Interviewer's evaluation form (Step 36: EVA-06; frontend only) | Done (`172b71a`); 478 frontend tests passing; checked live on 2026-12-22 (16 of 16) |
| HR's evaluation results (Step 37: EVA-07; frontend only) | Done (`4a8cb82`); 492 frontend tests passing; checked live on 2026-12-22 (13 of 13) |
| Workspace as steps (Step 38: EVA-08; frontend only) | Done (`a99c85d`); 499 frontend tests passing; checked live on 2026-12-23 (22 of 22) |
| Question marks, backend (Step 39: EVA-09; migration 017, changeset 018) | Done (`78776f5`); 938 backend and 500 frontend tests passing; checked live on 2026-12-23 (24 of 24) |
| Question marks, screens (Step 40: EVA-10; frontend only) | Done (`2452aa3`); 510 frontend tests passing; checked live on 2026-12-23 (22 of 22) |
| Competency scores from the question scores, backend (Step 41: EVA-11; migration 019) | Done (`5aabeee`); 963 backend tests passing; checked live on 2026-12-23 (16 of 16) |
| Competency scores from the question scores, screens (Step 42: EVA-12; frontend only) | Done (`3744e48`); 519 frontend tests; checked live on 2026-12-23 (22 of 22) |
| Report and hiring managers' access, backend (Step 43: RPT-02, RPT-03; migration 020) | Done (`3cf699e`); 994 backend tests; checked live on 2026-12-24 (27 of 27) |
| Report screens (Step 44: RPT-04; frontend only) | Done (`c8226dc`); 551 frontend tests; checked live on 2026-12-24 (30 of 30) |
| PDF export of the report (Step 45: RPT-05; frontend only, the browser's print dialog) | Done (`1362c01`, checked live on 2026-12-24, 15 of 15); a look at the print preview by the developer is recommended |
| Final hiring decision, backend (Step 46: RPT-06; migration 021) | Done (`fca4797`); 1014 backend tests; checked live on 2026-12-24 (32 of 32) |
| Final hiring decision, screens (Step 47: RPT-07; frontend only) | Done (`c900477`); 592 frontend tests; checked live on 2026-12-25 (27 of 27) |
| Audit log foundation (Step 48: AUD-05; migration 022) | Done (`528aa3e`); 1061 backend tests; checked live on 2026-12-25 (26 of 26) |
| Audit of the catalogue and of workspace reads (Step 49: AUD-06, AUD-02; no migration) | Done (`528aa3e`); 1081 backend tests; checked live on 2026-12-25 (46 of 46) |
| Reading the audit log (Step 50: AUD-07; no migration) | Done (`d58fe97`); 1094 backend tests; checked live on 2026-12-25 (30 of 30) |
| Audit screens (Step 51: AUD-08; frontend only) | Done (`1986467`); 623 frontend tests; checked live on 2026-12-25 (33 of 33) |
| Logging policy and health checks (Step 52: AUD-11, AUD-01; backend only) | Done (`b5fa424`, `3406ab5`); 1113 backend tests; checked live on 2026-12-25 (39 of 39) |
| Packaging and configuration per environment (Step 53: AUD-12; images, nginx, `compose.production.yaml`, `docs/operations.md`) | Done (`2533ec4`, `bd383bc`); reviewed (APPROVED WITH COMMENTS) and fixed; checked live on 2026-12-25 through the stack (43 of 43); the connect timeout to commit |
| Other business modules | Not started |

Do not treat a task as completed until it has been verified in the actual project.