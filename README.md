# TechGauge

Internal platform for managing technical interviews and evaluating software engineering candidates.
See [docs](docs) for requirements, architecture, database, API and roadmap.

## Prerequisites

- JDK 25
- Node.js 24
- Docker (local database and backend integration tests)

## Run locally

1. Copy `.env.example` to `.env` and set `DB_PASSWORD`, `DB_APP_PASSWORD` (the application's restricted database account), `TECHGAUGE_JWT_SECRET` (for example the output of
   `openssl rand -base64 32`), and `TECHGAUGE_ADMIN_EMAIL` and `TECHGAUGE_ADMIN_PASSWORD` for the first administrator.
   The file is ignored by Git.
2. Start PostgreSQL on port 5433: `docker compose up -d`. To use another local PostgreSQL instead, set `DB_HOST`,
   `DB_PORT` and the credentials in `.env` to it.
3. Start the backend: `cd backend`, then `./gradlew bootRun`
4. Start the frontend: `cd frontend`, then `npm install` and `npm run dev`

| Address | Purpose |
|---|---|
| http://localhost:5173 | Frontend (proxies `/api` to the backend) |
| http://localhost:8080/actuator/health | Backend health |
| http://localhost:8080/swagger-ui.html | API documentation, `local` profile only |

`bootRun` uses the `local` Spring profile by default. When running `BackendApplication` from IntelliJ,
set the active profile to `local` in the run configuration.

Open http://localhost:5173 and log in as the first administrator. The administrator password from `.env` is
temporary: the app asks for a new one at the first login. See `frontend/README.md`.

PostgreSQL applies the `.env` credentials, and creates the application's restricted account (`DB_APP_USERNAME`), only when its volume is first created. For a database that already exists, create that account by hand first (docs/operations.md, section 2.1). After changing them,
run `docker compose down -v`, which deletes the local data.

## Run the production-like stack

`docker compose -f compose.production.yaml up -d --build` builds the backend and frontend images and runs them with
their own PostgreSQL, without a Spring profile and without development data, at http://localhost:8088. It reads the
database credentials, `TECHGAUGE_JWT_SECRET` and the first administrator from `.env`, and keeps its data apart from
local development. See [docs/operations.md](docs/operations.md) for the images, the variables, the health checks and
HTTPS.

## Build and test

- Backend: `cd backend`, then `./gradlew build` (Docker must be running)
- Frontend: `cd frontend`, then `npm test`, `npm run build` and `npm run lint`
  - If Windows Smart App Control blocks oxlint's native module, run `npm run lint:docker` instead. It runs the same lint in a Linux container (Docker required) using the versions in `package-lock.json`.
  - GitHub Actions (`.github/workflows/frontend.yml`) runs lint, tests and the build for every push to `main` and every pull request that changes the frontend.
  - GitHub Actions (`.github/workflows/backend.yml`) runs `./gradlew build` (all tests, Testcontainers included) on Java 25, builds both Docker images and validates `compose.production.yaml` with dummy values, for every push to `main` and every pull request that changes the backend or the packaging. Nothing is pushed to a registry. See [docs/operations.md](docs/operations.md).
