# TechGauge – Claude Code Instructions

## 1. Project Overview

TechGauge is an internal platform for managing technical interviews and evaluating software engineering candidates.

The platform standardizes technical interview processes for:
- Senior Software Developers
- Senior Full-Stack Developers
- Software Architects
- Technical Leads

The main objectives are:
- Maintain a structured technical question bank.
- Define competencies and seniority levels.
- Create reusable interview templates.
- Manage candidates and interview processes.
- Allow interviewers to evaluate candidates consistently.
- Generate structured evaluation reports.
- Support evidence-based hiring decisions.

This is an AI-assisted development project. The human developer is responsible for architecture, technical decisions and final approval.

## 2. Technology Stack

### Backend
- Java 25
- Spring Boot
- Gradle
- Spring Web
- Spring Data JPA
- Spring Security
- Bean Validation
- PostgreSQL
- Liquibase
- REST APIs
- OpenAPI

### Frontend
- React
- TypeScript
- Vite
- React Hooks
- Functional components

### Infrastructure and Testing
- Docker
- JUnit 5
- Mockito
- Testcontainers
- Vitest
- React Testing Library
- Git

Do not introduce additional technologies or dependencies without explaining why they are needed and obtaining approval.

## 3. Architecture Principles

Use a **Modular Monolith** architecture.

Do not introduce microservices unless explicitly requested.

Backend modules should be organized by business functionality (feature-based packaging), not by technical layer.

Expected backend package structure:

com.lean.techgauge
- common
- config
- security
- user
- candidate
- engineeringrole
- seniority
- competency
- questionbank
- template
- interview
- evaluation
- reporting
- audit

Each module should encapsulate its business logic and expose only the functionality needed by other modules.

Architecture principles:
- SOLID
- Separation of concerns
- High cohesion and low coupling
- Dependency inversion
- Clear module boundaries
- Prefer simple solutions over unnecessary abstractions.

Avoid premature optimization and overengineering.

## 4. Main Business Modules

### Question Bank Management
Technical administrators maintain reusable interview questions.

A question should support:
- Title and question text
- Competency
- Seniority level
- Difficulty
- Question type
- Expected answer
- Evaluation rubric
- Follow-up questions
- Practical scenarios
- Tags
- Version and status

Question types include:
- Theoretical
- Coding
- System Design
- Architecture Decision
- Behavioral and Leadership

### Competency and Role Management
Define technical competencies and role profiles.

Examples of competencies:
- Java and JVM
- Spring Framework
- Database Design
- Concurrency
- Distributed Systems
- System Design
- Cloud and DevOps
- Security
- Leadership

Roles define required competencies, weights and minimum expected proficiency.

### Interview Template Management
Allow technical administrators to create reusable interview templates.

Templates should define:
- Target role and seniority
- Selected competencies
- Questions
- Competency weights
- Expected interview duration
- Mandatory competency thresholds

### Interview Management
HR should be able to:
- Create candidates
- Schedule interviews
- Select interview templates
- Assign interviewers
- Track interview status

An interview must preserve a snapshot of the questions, expected answers and evaluation rubrics used at the time of creation.

Changes to the question bank must not modify historical interviews.

### Evaluation
Interviewers evaluate candidates against structured rubrics.

Support:
- Individual interviewer assessments
- Competency-level scores
- Written feedback
- Evidence and observations
- Strengths and weaknesses
- Final recommendations

Scoring must be implemented in the backend.

Do not silently average conflicting interviewer assessments.

Mandatory competency thresholds must be considered independently of the overall score.

### Reporting
Provide structured interview reports for HR and hiring managers.

Reports should include:
- Overall evaluation
- Competency scores
- Interviewer feedback
- Strengths and weaknesses
- Hiring recommendation

## 5. Security and Authorization

Use Spring Security and role-based access control.

Initial application roles:
- HR
- INTERVIEWER
- TECHNICAL_ADMIN
- HIRING_MANAGER

Authorization must be enforced by the backend, not only by frontend visibility.

Security principles:
- Follow least privilege.
- Validate all incoming data.
- Never expose passwords or sensitive credentials.
- Do not commit secrets to Git.
- Protect confidential interviewer notes.
- Restrict access to expected answers and evaluation rubrics.
- Maintain audit logs for important operations.

Authentication (decided by the developer on 2026-12-18): TechGauge manages its own user accounts. Users log in with email and password; the backend issues a short-lived JWT access token (HS256, 15 minutes) and a rotated refresh token (8 hours, stored only as a hash, in an `HttpOnly` cookie). There is no external identity provider. Users can have several application roles. The approved design decisions are listed in `docs/backlog.md` (SEC section).

Company SSO may replace the password login later; keep roles and authorization checks independent of how users log in.

Do not change the authentication approach, add an identity provider, or introduce temporary authentication or security bypasses without approval.

## 6. Backend Development Guidelines

- Use constructor injection.
- Use DTOs for API requests and responses.
- Never expose JPA entities directly through REST APIs.
- Keep controllers thin.
- Put business logic in service/application layers.
- Use repositories for persistence.
- Use Bean Validation for request validation.
- Use appropriate HTTP status codes.
- Implement centralized exception handling.
- Use transactions at the service layer.
- Avoid unnecessary bidirectional JPA relationships.
- Avoid N+1 database queries.
- Use pagination for potentially large collections.
- Keep business rules out of controllers.

Use numeric identifiers: `bigint` identity columns in the database and `Long` in Java, `number` in TypeScript (decided by the developer on 2026-12-20, replacing UUIDs). Numeric IDs can be guessed, so every endpoint must check authorization on the backend for the resource it serves; never rely on an ID being hard to guess.

## 7. Database and Liquibase Guidelines

PostgreSQL is the primary database.

Liquibase is the only mechanism for managing database schema changes.

Rules:
- All schema changes must be versioned.
- Never use Hibernate ddl-auto=update.
- Use Hibernate ddl-auto=validate.
- Never modify an already executed migration.
- Create a new migration for every subsequent schema change.
- Use descriptive migration names.
- Define appropriate indexes, constraints and foreign keys.
- Use transactions where appropriate.

Database credentials must be provided through environment variables or local configuration.

Never commit passwords or secrets.

## 8. Frontend Development Guidelines

Use React with TypeScript.

Guidelines:
- Use functional components and React Hooks.
- Use TypeScript types and interfaces.
- Avoid using `any`.
- Keep components small and focused.
- Separate API communication from UI components.
- Keep business logic outside presentation components.
- Handle loading, error and empty states.
- Implement reusable components where appropriate.
- Avoid unnecessary global state.
- Follow accessibility best practices.

Use a consistent folder structure organized by features.

Do not introduce a state management library without demonstrating the need.

## 9. Testing Guidelines

Testing is required for every implemented feature.

### Backend
- JUnit 5
- Mockito
- Spring Boot integration tests
- Testcontainers for database integration tests

Test:
- Business logic
- Validation
- Authorization
- API behavior
- Database persistence
- Important edge cases

### Frontend
- Vitest
- React Testing Library

Test:
- Component behavior
- User interactions
- API integration states
- Validation
- Important business scenarios

Do not consider a feature complete until relevant tests pass.

## 10. Development Workflow

Follow this workflow for every feature:

1. Analyze the requirement.
2. Identify affected modules and existing code.
3. Propose an implementation plan.
4. Explain architectural decisions.
5. Wait for approval before implementing significant changes.
6. Implement the feature in small, logical steps.
7. Write or update tests.
8. Run relevant tests and build.
9. Review the changes and summarize the implementation.

Do not implement large features in one uncontrolled operation.

Do not modify unrelated files.

Do not overwrite existing functionality without explaining why.

If requirements are ambiguous, ask for clarification instead of making major assumptions.

## 11. AI-Assisted Development Rules

Claude Code is used as a development assistant.

The human developer retains responsibility for:
- Architecture
- Technical decisions
- Business rules
- Security decisions
- Code review
- Final approval

When asked to implement a feature:
- First inspect the existing code.
- Reuse existing patterns and conventions.
- Explain the proposed approach.
- Prefer incremental implementation.
- Do not introduce unnecessary abstractions.
- Do not add dependencies without approval.
- Do not make architectural changes without approval.

Never claim that code or tests work without actually running them.

## 12. Initial Development Priorities

Implement the platform incrementally in this order:

1. Project foundation and configuration
2. Database and Liquibase setup
3. Authentication and authorization
4. User and role management
5. Competency management
6. Question bank management
7. Interview template management
8. Candidate management
9. Interview scheduling and assignments
10. Evaluation and scoring
11. Reporting
12. Audit logging and production readiness

AI-powered functionality is a later phase.

Do not implement AI-generated questions, automatic candidate scoring or AI hiring decisions in the initial MVP.

## 13. General Rules

- Prefer maintainable code over clever code.
- Keep the architecture simple.
- Follow existing project conventions.
- Do not duplicate functionality.
- Do not leave unnecessary TODOs.
- Do not introduce speculative features.
- Document important architectural decisions.
- Explain trade-offs when multiple solutions are possible.
- Always consider security, maintainability and testability.