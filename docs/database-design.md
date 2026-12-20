# TechGauge – Database Design

**Document status:** Initial version 1.0  
**Database:** PostgreSQL  
**ORM:** Spring Data JPA / Hibernate  
**Schema management:** Liquibase

---

## 1. Database Design Principles

The database is designed around the main TechGauge business entities.

The design should prioritize:
- Data integrity.
- Referential integrity.
- Clear ownership of business data.
- Historical data preservation.
- Auditability.
- Efficient querying.
- Maintainability.

Use a relational database model.

Use UUID primary keys for business entities unless a specific technical reason justifies another approach.

Use database constraints to enforce important invariants.

All database schema changes must be managed through Liquibase.

Development data (decided by the developer on 2026-12-20) is a Liquibase changeset with the context `seed`: migration 007 (`007-seed-development-data.yaml`) inserts five seniority levels, the nine competencies of `CLAUDE.md` and the four target engineering roles, with fixed UUIDs (`a0000000-…` levels, `b0000000-…` competencies, `c0000000-…` roles) and a rollback that deletes them.
- `application.properties` sets `spring.liquibase.contexts=main`, so the seed is never applied outside the `local` profile. Without a named context Liquibase would run every changeset.
- The `local` profile sets `main,seed`.
- Changesets without a context always run. Schema changesets never get a context.
- Tests run without the seed; `DevelopmentSeedTests` applies it in its own database container.

## 2. Main Domain Areas

The database is organized into the following logical areas:

1. Users and authorization.
2. Roles and competencies.
3. Question bank.
4. Interview templates.
5. Candidates.
6. Interviews and assignments.
7. Evaluations.
8. Audit logging.

## 3. Entity Overview

```text
USER
 |
 +---- USER_ROLE ---- ROLE
 |
 +---- INTERVIEWER_ASSIGNMENT ---- INTERVIEW
                                      |
                                      +---- CANDIDATE
                                      |
                                      +---- INTERVIEW_TEMPLATE
                                      |
                                      +---- INTERVIEW_QUESTION_SNAPSHOT
                                      |
                                      +---- EVALUATION
                                                  |
                                                  +---- EVALUATION_SCORE
```

Additional relationships:

```text
ENGINEERING_ROLE
 |
 +---- ENGINEERING_ROLE_COMPETENCY ---- COMPETENCY
                                |
                                +---- QUESTION
                                |
                                +---- TEMPLATE_COMPETENCY

QUESTION
 |
 +---- QUESTION_VERSION

INTERVIEW_TEMPLATE
 |
 +---- TEMPLATE_QUESTION
```

This is a conceptual overview. Exact table structures and cardinalities should be finalized during implementation.

## 4. User and Authorization Entities

### 4.1 USER

Represents an application user.

Suggested fields:

| Field | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| email | VARCHAR | Unique email |
| first_name | VARCHAR | First name |
| last_name | VARCHAR | Last name |
| active | BOOLEAN | Account status |
| created_at | TIMESTAMP | Creation timestamp |
| updated_at | TIMESTAMP | Last update |

Implemented in migration 005 (`005-create-user-tables.yaml`) as table `app_user` (`user` is reserved in PostgreSQL). TechGauge manages its own accounts (decision of 2026-12-18), so the table stores password hashes.

| Column | Type | Rules |
|---|---|---|
| email | varchar(254) | Required, printable ASCII (checked by the service), stored in lowercase (check `ck_app_user_email`), unique (`uq_app_user_email`). |
| first_name, last_name | varchar(100) | Required, not blank. |
| password_hash | varchar(255) | Required. BCrypt with the algorithm prefix (for example `{bcrypt}`). |
| must_change_password | boolean | True for passwords set by an administrator. |
| password_changed_at | timestamptz | When the password was last set. |
| tokens_valid_from | timestamptz | Added in migration 006. Set by password changes, password resets and deactivation (not by reactivation). Access tokens issued before this second and refresh tokens created before this time are rejected. |
| failed_login_attempts | int | At least 0. Reset by a successful login or a password reset. |
| locked_until | timestamptz | Set for 15 minutes after 5 consecutive failed logins. |
| active | boolean | Users are deactivated, never deleted. |
| version | bigint | Optimistic locking. |

Differences from the suggested fields:
- No `external_id` (identity provider subject). A later migration adds it if company SSO replaces the password login.

### 4.2 ROLE

Represents an application authorization role. It is unrelated to ENGINEERING_ROLE, which describes a technical position.

Examples:
- HR
- INTERVIEWER
- TECHNICAL_ADMIN
- HIRING_MANAGER

Suggested fields:
- id
- code
- name
- description
- created_at

Not created as a table. The four application roles are fixed in code (`ApplicationRole`) because the authorization annotations refer to them; the database checks the codes in `app_user_role`.

### 4.3 USER_ROLE

Associates users with application roles.

Suggested fields:
- user_id
- role_id
- assigned_at
- assigned_by

A user may have multiple roles if this is enabled by the authorization model.

Implemented in migration 005 as `app_user_role (user_id, role, assigned_at)`: primary key on `(user_id, role)`, foreign key to `app_user`, check `ck_app_user_role_role` on the four role codes, index on `role`. `assigned_at` is filled by the database and kept while the role remains. Users can have several roles (decision of 2026-12-18); the service requires at least one. `assigned_by` waits for audit logging (Phase 10).

### 4.4 REFRESH_TOKEN

Implemented in migration 006 (`006-create-refresh-token-table.yaml`), which also adds `app_user.tokens_valid_from` (§4.1). One row per refresh token; the token itself is never stored.

| Column | Type | Rules |
|---|---|---|
| user_id | uuid | Required. Foreign key to `app_user`, indexed. |
| family_id | uuid | All tokens of one login. Indexed. |
| token_hash | varchar(64) | SHA-256 of the token, lowercase hex (check `ck_refresh_token_hash`), unique. |
| expires_at | timestamptz | 8 hours after the login; replacement tokens keep it. Later than `created_at`. Indexed for the cleanup. |
| used_at | timestamptz | Set when the token is replaced. |
| revoked_at | timestamptz | Set when the login ends (logout, reuse after the grace period, password change). |
| created_at | timestamptz | Tokens created before the user's `tokens_valid_from` are rejected. |

A daily job deletes tokens that expired more than a day ago.

## 5. Engineering Roles and Competencies

### 5.1 ENGINEERING_ROLE

Represents a technical position being assessed.

Examples:
- Senior Java Developer.
- Senior Full-Stack Developer.
- Software Architect.
- Technical Lead.

Suggested fields:
- id
- name
- description
- seniority_level_id
- default_duration_minutes
- active
- version
- created_at
- updated_at

Each engineering role has exactly one seniority level.

Implemented in migration 003 (`003-create-engineering-role-tables.yaml`):

| Column | Type | Rules |
|---|---|---|
| name | varchar(100) | Required, not blank. Unique among active roles, ignoring case (partial unique index `uq_engineering_role_active_name` on `lower(name) where active`). |
| description | varchar(2000) | Optional. |
| seniority_level_id | uuid | Required. Foreign key to `seniority_level`, indexed. |
| default_duration_minutes | int | Required, 15–480. |
| active | boolean | New roles start inactive. |
| version | bigint | Optimistic locking. Also incremented when the competency set changes. |

The module refers to seniority levels and competencies by ID only (no JPA relation across modules); the database foreign keys enforce the references. Seniority levels and competencies are never deleted, so the references stay valid.

### 5.2 SENIORITY_LEVEL

Defines the configurable seniority taxonomy. Implemented in migration 001.

| Field | Type | Rules |
|---|---|---|
| id | UUID | Primary key |
| code | VARCHAR(50) | Required, unique, starts with an uppercase letter, then uppercase letters, digits and underscores |
| name | VARCHAR(100) | Required, contains visible characters, no control, invisible formatting or unpaired surrogate characters |
| description | VARCHAR(2000) | Optional, no control characters except tabs and line breaks, no unpaired surrogates |
| display_order | INT | Required, zero or greater |
| active | BOOLEAN | Required |
| version | BIGINT | Required, optimistic locking |
| created_at, updated_at | TIMESTAMP WITH TIME ZONE | Required |

Examples:
- JUNIOR
- MID
- SENIOR
- LEAD
- ARCHITECT

Avoid hardcoding seniority assumptions into business logic.

### 5.3 COMPETENCY

Represents a technical or professional skill.

Examples:
- Java and JVM.
- Spring Framework.
- Database Design.
- Distributed Systems.
- System Design.
- Cloud and DevOps.
- Technical Leadership.

Implemented in migration 002.

| Field | Type | Rules |
|---|---|---|
| id | UUID | Primary key |
| name | VARCHAR(100) | Required, contains visible characters, no control, invisible formatting or unpaired surrogate characters. Unique among active competencies, ignoring case |
| description | VARCHAR(2000) | Optional, no control characters except tabs and line breaks, no unpaired surrogates |
| category | VARCHAR(30) | Required, one of the fixed categories |
| evaluation_criteria | VARCHAR(4000) | Required, contains visible characters, no control characters except tabs and line breaks, no unpaired surrogates |
| active | BOOLEAN | Required |
| version | BIGINT | Required, optimistic locking |
| created_at, updated_at | TIMESTAMP WITH TIME ZONE | Required |

Categories are a fixed list: BACKEND, FRONTEND, DATA, ARCHITECTURE, CLOUD_DEVOPS, SECURITY, QUALITY, LEADERSHIP, SOFT_SKILLS. They are stored by name and enforced by a check constraint, so adding a category requires a new migration.

Name uniqueness is enforced by the partial unique index `uq_competency_active_name` on `lower(name)` for active rows. Case folding of non-ASCII letters depends on the database locale. Every TechGauge database must therefore be created with a UTF-8 linguistic locale such as `en_US.utf8`, which folds them (for example, "ŠEF" and "šef" are duplicates); with the `C` locale only ASCII letters would be folded. The local Docker Compose and Testcontainers databases use `en_US.utf8`. Unicode normalization forms are not unified.

"Expected proficiency by seniority" for a competency is deferred by decision. Until it is designed, the expected proficiency is defined per engineering role (`expected_score`, Step 3).

Competencies are deactivated, never deleted. If the meaning of a competency changes, create a new one and deactivate the old one. Historical interviews use only their own snapshots.

### 5.4 ENGINEERING_ROLE_COMPETENCY

Associates engineering roles with required competencies.

Suggested fields:
- id
- engineering_role_id
- competency_id
- weight
- mandatory
- minimum_score
- expected_score
- display_order

Business rules:
- A competency can appear only once per engineering role.
- Weights are whole percentages from 1 to 100. Their total can never exceed 100 and must equal 100 for an active role.
- minimum_score is the minimum acceptable assessment score. It is optional and allowed only for mandatory competencies.
- expected_score is the expected proficiency for the role. It is optional and cannot be lower than minimum_score.
- Both scores use the 1–5 scale.

Implementation notes (migration 003):
- The table has no `id` column. The composite primary key `(engineering_role_id, competency_id)` identifies a row and enforces that a competency appears once per role. The rows are only ever read and replaced as part of their role (a JPA element collection), so a surrogate key is not needed.
- `display_order` (0-based) is the position in the list sent by the client.
- Check constraints cover the weight range, both score ranges, `minimum_score` only when mandatory, and `expected_score >= minimum_score`. The total weight spans several rows and is enforced by the service.
- `competency_id` is indexed for lookups from the competency side.

## 6. Question Bank

### 6.1 QUESTION

Represents a reusable question in the question bank.

Suggested fields:
- id
- title
- competency_id
- question_type
- difficulty
- estimated_duration_minutes
- status
- current_version_id
- created_by
- created_at
- updated_at

Question content should be versioned.

Implemented in migration 004 (`004-create-question-bank-tables.yaml`). The question holds the metadata, which is edited in place; the content is versioned (§6.2).

| Column | Type | Rules |
|---|---|---|
| title | varchar(200) | Required, not blank. Not unique. |
| competency_id | uuid | Required. Foreign key to `competency`, indexed. |
| question_type | varchar(30) | THEORETICAL, CODING, SYSTEM_DESIGN, ARCHITECTURE_DECISION, BEHAVIORAL_LEADERSHIP. |
| difficulty | varchar(20) | BASIC, INTERMEDIATE, ADVANCED, EXPERT. |
| estimated_duration_minutes | int | Required, 1–120. |
| status | varchar(20) | DRAFT, ACTIVE, ARCHIVED (§6.3). |
| current_version_number | int | The current content version, at least 1. |
| version | bigint | Optimistic locking. Also incremented when a content version is added. |

Differences from the suggested fields:
- `current_version_number` replaces `current_version_id`. A foreign key from the question to its current version, next to the version's foreign key to its question, would make the two tables reference each other; the unique `(question_id, version_number)` key identifies the current version just as well.
- `created_by` is deferred until user management exists (SEC-06); a later migration adds it.

Related tables:
- `question_seniority_level (question_id, seniority_level_id)`: the levels a question applies to, at least one (checked by the service). Primary key on both columns, foreign keys to `question` and `seniority_level`, index on `seniority_level_id`.
- `question_tag (question_id, tag)`: tags of up to 50 characters, lowercase letters and digits in words separated by single hyphens (check `ck_question_tag_format`), at most 10 per question (checked by the service). Primary key on both columns, index on `tag`.

### 6.2 QUESTION_VERSION

Stores an immutable version of question content.

Suggested fields:
- id
- question_id
- version_number
- question_text
- expected_answer
- evaluation_rubric
- practical_scenario
- follow_up_questions
- created_by
- created_at

A new version should be created when meaningful question content or evaluation criteria change.

Implementation (migration 004):
- Every content change creates a version, also while the question is a DRAFT. Versions are never updated or deleted (`@Immutable` entity, no version column).
- `version_number` starts at 1 and is unique per question (`uq_question_version_number`).
- Limits: `question_text` varchar(4000) and `expected_answer` varchar(8000), both required; `practical_scenario` varchar(4000), optional.
- The rubric is structured: `rubric_score_1` to `rubric_score_5`, one required description (varchar(1000)) per score of the 1–5 evaluation scale. `evaluation_rubric` is not used.
- Follow-up questions are stored in `question_version_follow_up (question_version_id, position, text)`: at most 10 per version (position 0–9), each up to 1000 characters and not blank.
- `created_by` is deferred, as on the question.

Previously created interviews must continue using their original snapshots.

Question tags may be represented using a separate QUESTION_TAG table or another appropriately normalized structure.

Question-to-seniority applicability may also require a join table.

### 6.3 QUESTION_STATUS

Initial lifecycle:
- DRAFT
- ACTIVE
- ARCHIVED

Only active questions should be selectable in newly created templates unless an explicitly authorized exception is implemented.

Allowed transitions: DRAFT → ACTIVE, DRAFT → ARCHIVED, ACTIVE → ARCHIVED, ARCHIVED → ACTIVE. A question never returns to DRAFT. Archived questions are read-only until they are reactivated. Questions are never deleted. The status is a varchar column with a check constraint, not a table.

## 7. Interview Templates

### 7.1 INTERVIEW_TEMPLATE

Represents a reusable interview configuration.

Suggested fields:
- id
- name
- description
- engineering_role_id
- seniority_level_id
- duration_minutes
- status
- version
- created_by
- created_at
- updated_at

Templates should have their own version history or immutable published versions.

### 7.2 TEMPLATE_COMPETENCY

Associates competencies with a template.

Suggested fields:
- id
- template_id
- competency_id
- weight
- mandatory
- minimum_score
- display_order

### 7.3 TEMPLATE_QUESTION

Associates questions with a template.

Suggested fields:
- id
- template_id
- question_id
- question_version_id
- competency_id
- display_order
- allocated_duration_minutes

The selected question version must be identifiable.

Template modifications must not affect interviews already created.

## 8. Candidate Management

### 8.1 CANDIDATE

Represents a person participating in a recruitment process.

Suggested fields:
- id
- first_name
- last_name
- email
- phone
- status
- created_at
- updated_at
- created_by

Candidate personal data must be protected.

Define retention and deletion behavior before production use.

### 8.2 CANDIDATE_POSITION

If candidates may apply for multiple roles or recruitment processes, represent applications separately.

Suggested fields:
- id
- candidate_id
- engineering_role_id
- recruitment_reference
- status
- applied_at
- created_at

This avoids incorrectly assuming that one candidate can only participate in one recruitment process.

The final relationship should be decided based on actual recruitment workflows.

## 9. Interview Management

### 9.1 INTERVIEW

Represents a scheduled or completed technical interview.

Suggested fields:
- id
- candidate_id
- candidate_position_id
- template_id
- template_version
- engineering_role_id
- scheduled_at
- duration_minutes
- status
- created_by
- created_at
- updated_at

An interview may contain one or more assigned interviewers.

### 9.2 INTERVIEWER_ASSIGNMENT

Associates users with interviews.

Suggested fields:
- id
- interview_id
- interviewer_user_id
- assignment_status
- assigned_at
- assigned_by

Consider a unique constraint on interview_id and interviewer_user_id.

### 9.3 INTERVIEW_QUESTION_SNAPSHOT

Stores the question content used in a specific interview.

Suggested fields:
- id
- interview_id
- original_question_id
- original_question_version_id
- competency_id
- question_title
- question_text
- expected_answer
- evaluation_rubric
- practical_scenario
- follow_up_questions
- question_type
- difficulty
- display_order
- estimated_duration_minutes

The snapshot must preserve the actual content, not merely reference the current question bank record.

### 9.4 INTERVIEW_COMPETENCY_SNAPSHOT

Stores the competency configuration used by the interview.

Suggested fields:
- id
- interview_id
- competency_id
- competency_name
- competency_description
- weight
- mandatory
- minimum_score
- display_order

This ensures historical scoring uses the correct configuration even if the role or template changes later.

## 10. Evaluation

### 10.1 EVALUATION

Represents an individual interviewer's assessment.

Suggested fields:
- id
- interview_id
- interviewer_user_id
- status
- overall_recommendation
- general_feedback
- strengths
- weaknesses
- submitted_at
- created_at
- updated_at

An interviewer should have one primary evaluation per interview unless the business process explicitly requires multiple evaluation sessions.

### 10.2 EVALUATION_SCORE

Stores individual competency assessments.

Suggested fields:
- id
- evaluation_id
- interview_competency_snapshot_id
- score
- feedback
- evidence
- created_at
- updated_at

Score range: 1–5.

Database constraints and backend validation should reject values outside the allowed range.

### 10.3 EVALUATION_RECOMMENDATION

Initial recommendation values may include:
- STRONG_YES
- YES
- MIXED
- NO
- STRONG_NO

These values are recommendations, not automatic hiring decisions.

The final vocabulary can be configured.

## 11. Reporting and Audit

### 11.1 AUDIT_LOG

Records important application operations.

Suggested fields:
- id
- actor_user_id
- action
- entity_type
- entity_id
- occurred_at
- correlation_id
- details

Audit details must not unnecessarily duplicate confidential personal information.

Audit records should be protected from unauthorized modification.

### 11.2 REPORTING

Initial reports should preferably be calculated from authoritative interview and evaluation data.

Avoid duplicating calculated scores in separate tables unless there is a demonstrated performance or reporting requirement.

If report snapshots are needed, they should have explicit versioning and generation timestamps.

## 12. Important Database Constraints

The database should enforce:

- Unique user email where appropriate.
- Unique application role codes.
- Unique competency names or codes according to business rules.
- Foreign key relationships.
- Valid evaluation score range.
- Valid competency weight values.
- Unique interviewer assignment per interview/user where appropriate.
- Required interview snapshot data.
- Required question version references.
- Appropriate not-null constraints.

Business rules that span multiple records must also be enforced in backend transactions.

## 13. Indexing Strategy

Consider indexes on:

- USER.email.
- CANDIDATE.email.
- INTERVIEW.candidate_id.
- INTERVIEW.scheduled_at.
- INTERVIEW.status.
- INTERVIEWER_ASSIGNMENT.interviewer_user_id.
- QUESTION.competency_id.
- QUESTION.status.
- QUESTION_VERSION.question_id.
- EVALUATION.interview_id.
- EVALUATION_SCORE.evaluation_id.
- AUDIT_LOG.entity_type and entity_id.
- AUDIT_LOG.occurred_at.

Review indexes against actual queries and query plans.

Avoid creating indexes without a concrete access pattern.

## 14. Data Integrity and Transactional Rules

Examples of operations that should be transactional:

### Creating an Interview
1. Validate candidate.
2. Validate template.
3. Validate assigned interviewers.
4. Create interview.
5. Capture template and question snapshots.
6. Capture competency weights and thresholds.
7. Create interviewer assignments.
8. Commit the transaction.

If any required step fails, the operation should roll back.

### Submitting an Evaluation
1. Validate interviewer assignment.
2. Validate interview status.
3. Validate scores and required competencies.
4. Persist individual evaluation.
5. Record submission information.
6. Commit the transaction.

### Changing Question Content
1. Preserve previous version.
2. Create a new question version.
3. Update the current version reference.
4. Preserve historical interviews unchanged.

## 15. Liquibase Organization

Suggested structure:

```text
backend/src/main/resources/db/changelog/
│
├── db.changelog-master.yaml
│
├── changes/
│   ├── 001-create-seniority-level-table.yaml
│   ├── 002-create-competency-table.yaml
│   ├── 003-create-engineering-role-tables.yaml
│   └── ...
```

Migrations are numbered in the order they are created. User, question bank, template, candidate, interview, evaluation and audit tables follow with their modules.

Master changelog example:

```yaml
databaseChangeLog:
  - include:
      file: db/changelog/changes/001-create-seniority-level-table.yaml
  - include:
      file: db/changelog/changes/002-create-competency-table.yaml
```

Rules:
- Use unique changeset IDs.
- Use descriptive authors.
- Never edit changesets already applied to shared environments.
- Add new changesets for subsequent modifications.
- Test migrations against PostgreSQL.
- Keep migration files in Git.

## 16. Open Database Decisions

- Whether question content should be versioned using relational version tables or another model.
- Whether templates need explicit published versions.
- Whether candidates can participate in multiple recruitment processes.
- Whether interview sessions should be separate from interviews.
- Whether interview notes need field-level or separate-table access restrictions.
- Whether candidate CVs are stored externally or in the application.
- Whether evaluation corrections require immutable revision records.
- Whether soft deletion is required for specific entities.
- Exact data retention and anonymization policies.

The proposed model is a starting point. Finalize the schema before implementing all migrations.