# TechGauge – Software Architecture

**Document status:** Initial version 1.0  
**Architecture style:** Modular Monolith  
**Backend:** Java 25, Spring Boot, Gradle  
**Frontend:** React, TypeScript, Vite  
**Database:** PostgreSQL

---

## 1. Architectural Overview

TechGauge is designed as a modular monolithic application.

The backend is a single deployable Spring Boot application containing multiple business modules.

The frontend is a separate React application communicating with the backend through REST APIs.

PostgreSQL is the primary persistence layer.

The architecture prioritizes:
- Simplicity.
- Maintainability.
- Clear business boundaries.
- Testability.
- Security.
- Future extensibility.

Microservices are not part of the initial architecture.

## 2. High-Level Architecture

```text
                   USERS
                     |
                     v
             React Application
             React + TypeScript
                     |
                 HTTPS/REST
                     |
                     v
          Spring Boot Application
              Modular Monolith
                     |
       +-------------+-------------+
       |             |             |
       v             v             v
   Question      Interview      Evaluation
    Module        Module          Module
       |             |             |
       +-------------+-------------+
                     |
                     v
              Shared Infrastructure
          Security / Persistence / Audit
                     |
                     v
                PostgreSQL
```

The application should be independently testable at module level while remaining a single deployable backend.

## 3. Technology Stack

### Backend

| Technology | Responsibility |
|---|---|
| Java 25 | Programming language |
| Spring Boot | Application framework |
| Gradle | Build and dependency management |
| Spring Web | REST APIs |
| Spring Data JPA | Persistence |
| Hibernate | ORM |
| Spring Security | Authentication and authorization |
| Bean Validation | Input validation |
| PostgreSQL | Relational database |
| Liquibase | Database migrations |
| Spring Boot Actuator | Health and operational endpoints |
| OpenAPI | API documentation |

### Frontend

| Technology | Responsibility |
|---|---|
| React | UI framework |
| TypeScript | Static typing |
| Vite | Development server and build |
| React Hooks | Component state and lifecycle |

Additional frontend libraries should be introduced only when a concrete requirement justifies them.

### Testing

| Technology | Responsibility |
|---|---|
| JUnit 5 | Backend unit tests |
| Mockito | Mocking |
| Spring Boot Test | Application integration tests |
| Testcontainers | Database integration tests |
| Vitest | Frontend unit tests |
| React Testing Library | Component tests |

### Infrastructure

- Docker for local and deployed containerization.
- Git for version control.
- CI/CD pipeline to be defined according to deployment environment.

## 4. Backend Architecture

Use feature-based packaging.

Expected structure:

```text
backend/
└── src/main/java/com/lean/techgauge/
    |
    ├── TechGaugeApplication.java
    |
    ├── common/
    |
    ├── config/
    |
    ├── security/
    |
    ├── user/
    |
    ├── candidate/
    |
    ├── engineeringrole/
    |
    ├── seniority/
    |
    ├── competency/
    |
    ├── questionbank/
    |
    ├── template/
    |
    ├── interview/
    |
    ├── evaluation/
    |
    ├── reporting/
    |
    └── audit/
```

Each business module should encapsulate its own implementation.

A typical module may contain:

```text
competency/
├── controller/
├── service/
├── repository/
├── entity/
├── dto/
└── mapper/
```

This is an illustrative internal structure, not a requirement that every module must contain every folder.

Small modules use one flat package instead, so that entities, repositories and services can be package-private and the compiler enforces module boundaries. Other modules may only use the public contracts of a module.

The `common` package contains only shared API infrastructure: error handling, pagination, search, text validation rules and shared request types. It must not contain business logic.

### 4.1 Presentation Layer

Responsibilities:
- REST endpoints.
- Request parsing.
- Input validation.
- Response mapping.
- HTTP status handling.

Controllers should remain thin.

They must not contain business calculations or complex workflows.

### 4.2 Application and Business Layer

Responsibilities:
- Business rules.
- Use-case orchestration.
- Transaction boundaries.
- Authorization checks where appropriate.
- Coordination between domain objects and persistence.

Business logic must not be implemented in controllers.

### 4.3 Persistence Layer

Responsibilities:
- Repository interfaces.
- Database queries.
- Entity persistence.
- Query optimization.

Avoid leaking persistence concerns into the API layer.

### 4.4 DTOs and Mapping

Use separate request and response DTOs.

Do not expose JPA entities directly through REST endpoints.

Use explicit mapping between persistence models and API contracts.

## 5. Business Module Responsibilities

### User Module
- User profile.
- User status.
- Application roles.
- User management.

### Security Module
- Authentication integration.
- Authorization.
- Security configuration.
- Current user context.

### Candidate Module
- Candidate profile.
- Recruitment status.
- Candidate history.
- Candidate data management.

### Engineering Role Module
- Engineering roles (technical positions being assessed). Application roles used for permissions belong to the User Module.
- Role requirements.
- Role-to-competency associations.

### Seniority Module
- Seniority level definitions, reused by engineering roles, questions and templates.

### Competency Module
- Competency definitions.
- Categories.
- Proficiency expectations.
- Competency evaluation criteria.

### Question Bank Module
- Question CRUD.
- Question lifecycle.
- Question search.
- Question versioning.
- Expected answers and rubrics.

### Template Module
- Interview templates.
- Template configuration.
- Competency weights.
- Question selection.
- Mandatory thresholds.

### Interview Module
- Interview creation.
- Scheduling.
- Interviewer assignment.
- Interview lifecycle.
- Question snapshots.

### Evaluation Module
- Individual evaluations.
- Scores.
- Feedback.
- Scoring calculations.
- Recommendations.

### Reporting Module
- Candidate reports.
- Interview summaries.
- Score presentation.
- PDF generation.

### Audit Module
- Audit events.
- Actor identification.
- Entity references.
- Change history.

## 6. Module Boundaries and Dependencies

Modules should have clear responsibilities.

Expected dependency direction:

```text
REST Controllers
       |
       v
Application Services
       |
       v
Domain / Business Logic
       |
       v
Repositories
       |
       v
PostgreSQL
```

Cross-module communication should use clearly defined service interfaces or application-level contracts.

Avoid:
- Circular module dependencies. For example, the authorization annotations and `CurrentUser` live in `common`, so that every module can use them while `security` depends on `user` only.
- Accessing another module's repositories directly.
- Sharing mutable internal entities between modules.
- Putting all business logic into a common utility package.

Agreed dependencies: `engineeringrole` depends on `competency` and `seniority`, which do not depend on it or on each other.

The remaining module dependency graph should be refined during implementation.

## 7. Frontend Architecture

The frontend should be organized by business features.

Suggested structure:

```text
frontend/src/
├── app/
│   ├── App.tsx
│   ├── routes/
│   └── providers/
│
├── features/
│   ├── authentication/
│   ├── dashboard/
│   ├── candidates/
│   ├── competencies/
│   ├── question-bank/
│   ├── interview-templates/
│   ├── interviews/
│   ├── evaluations/
│   ├── reports/
│   └── user-management/
│
├── components/
│   ├── common/
│   └── layout/
│
├── services/
│   └── api/
│
├── hooks/
├── types/
├── utils/
└── main.tsx
```

Responsibilities:

- `app`: application initialization, routing and providers.
- `features`: feature-specific UI and behavior.
- `components`: reusable UI components.
- `services/api`: backend communication.
- `hooks`: reusable React hooks.
- `types`: shared frontend TypeScript types.
- `utils`: generic utilities.

Avoid placing business logic inside presentation components.

## 8. API Communication

The frontend communicates with the backend through REST APIs.

Initial local development addresses:

- Frontend: http://localhost:5173
- Backend: http://localhost:8080

Use a centralized API client.

Do not hardcode backend URLs throughout components.

Configure the frontend development proxy or an environment-based API base URL.

All API operations must handle:
- Loading states.
- Successful responses.
- Validation errors.
- Authorization failures.
- Unexpected server errors.

API contracts should be documented using OpenAPI.

## 9. Database Architecture

PostgreSQL is the primary relational database.

Spring Data JPA and Hibernate provide ORM capabilities.

Liquibase is responsible for all schema changes.

Rules:
- Use versioned migration files.
- Do not use Hibernate schema auto-update.
- Use `ddl-auto=validate`.
- Add database constraints for important business invariants.
- Use indexes for frequently queried fields.
- Use UUID identifiers unless there is a justified alternative.
- Use transactions for multi-step business operations.

The database model must preserve historical interview snapshots.

## 10. Security Architecture

Use Spring Security.

Authentication approach (decided 2026-12-18): TechGauge manages its own accounts. Users log in with email and password, and the backend issues a short-lived JWT access token and a rotated refresh token. There is no external identity provider; company SSO can replace the password login later without changing roles or authorization checks. Details: `backlog.md`, SEC section (D1-D19).

The application must distinguish authentication from authorization.

Authentication answers: Who is the user?

Authorization answers: What can the user do?

Use backend-enforced role and resource-based authorization.

Sensitive data includes:
- Candidate personal information.
- Expected technical answers.
- Interviewer notes.
- Evaluation details.

Do not rely exclusively on frontend restrictions.

Use HTTPS in deployed environments and secure secret management.

## 11. Historical Data and Versioning

Question bank content and interview templates are reusable and changeable.

Interviews are historical business records.

Therefore, creating an interview must capture the exact content and configuration used at creation time.

Snapshots should include:
- Question text.
- Expected answer.
- Rubric.
- Question type.
- Competency association.
- Competency weight.
- Mandatory threshold.
- Relevant template information.

The interview must not depend on mutable question bank content for historical evaluation.

## 12. Transaction Management

Transactions should be managed at the application/service layer.

Examples:
- Creating an interview and its question snapshots.
- Assigning interviewers.
- Submitting an evaluation.
- Updating related business records.

Avoid unnecessarily large transactions.

## 13. Observability and Operations

Use Spring Boot Actuator for health and operational endpoints.

Logging should:
- Use structured, meaningful messages.
- Include correlation information where practical.
- Avoid logging passwords, tokens or confidential candidate data.
- Include sufficient context for troubleshooting.

Metrics and distributed tracing can be added when deployment and operational requirements are known.

## 14. Deployment Architecture

Initial development uses local processes:

- React development server.
- Spring Boot application.
- Local PostgreSQL database.

Docker should be used to make local database setup and later deployment reproducible.

Production deployment topology is not yet defined.

Do not introduce Kubernetes, message brokers, Redis or distributed infrastructure into the MVP without a demonstrated requirement.

## 15. Architectural Decisions

| Decision | Current direction |
|---|---|
| Architecture | Modular monolith |
| Backend | Spring Boot |
| Frontend | React + TypeScript |
| Database | PostgreSQL |
| ORM | Spring Data JPA |
| Migrations | Liquibase |
| API | REST |
| Authentication | Own accounts with JWT access tokens (HS256, 15 minutes) and rotated refresh tokens (8 hours, `HttpOnly` cookie), decided 2026-12-18 and implemented in Steps 5 and 6. Stateless; every endpoint except health, login, refresh, logout (and local API docs) requires a token |
| Testing | Unit + integration + frontend tests |
| Deployment | Docker planned |
| Messaging | Not required initially |
| Caching | Not required initially |
| AI integration | Future phase |

## 16. Open Architecture Decisions

- Frontend routing library.
- UI component library and visual design system.
- Frontend state management requirements.
- Exact API versioning strategy.
- Deployment environment.
- File and CV storage strategy.
- Email notification provider.
- PDF generation approach.
- Backup and disaster recovery requirements.

These decisions should be made when the relevant functionality is designed.