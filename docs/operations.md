# TechGauge – Operations

How TechGauge is packaged, configured and run outside development (Step 53, AUD-12). Step 57 (AUD-15) adds backup
and restore, the deployment steps and the security notes.

## 1. Images

| Image | Built from | Contents |
|---|---|---|
| Backend | `backend/Dockerfile` | The Spring Boot application on `eclipse-temurin:25-jre`, as the unprivileged user `techgauge`, in layers (libraries first, the application last). Listens on 8080. |
| Frontend | `frontend/Dockerfile` | The built React application served by `nginx:1.31-alpine`, which forwards `/api/` to the backend (`TECHGAUGE_BACKEND_URL`). Listens on 80. |

- Neither image contains a secret, an `.env` file or a setting per environment: everything comes from the environment when the container starts. The `.dockerignore` files keep local files out of the builds.
- The backend image is built without running the tests: they need Docker (Testcontainers) and run with `./gradlew build` and in CI.
- The frontend build is the same for every environment, because the application calls `/api` on its own address (no CORS, decision D14).
- Base images: `nginx` is pinned to its minor version (1.31), `eclipse-temurin` (25) and `node` (24) to their major version, and PostgreSQL to its exact version. A rebuild can therefore bring newer patch releases; pinning by digest with automatic updates is not part of the CI workflow (section 6).

## 2. Configuration

The backend runs without a Spring profile in every environment except development. Without a profile it is safe by
default: the refresh token cookie is `Secure`, the API documentation and the development data are off, and only health
is exposed. The `local` profile (development only) relaxes these and reads `.env`.

| Variable | Required | Meaning |
|---|---|---|
| `DB_HOST`, `DB_PORT`, `DB_NAME` | Yes | The PostgreSQL database. The backend's defaults (`localhost`, `5433`, `techgauge`) are for development only. |
| `DB_USERNAME`, `DB_PASSWORD` | Yes | The database's owner account. Only Liquibase uses it (migrations and grants); the application does not. |
| `DB_APP_USERNAME`, `DB_APP_PASSWORD` | Yes | The application's restricted database account (AUD-09, section 2.1). The backend does not start without them, and there is no fallback to the owner. |
| `TECHGAUGE_JWT_SECRET` | Yes | Base64 of at least 32 random bytes (`openssl rand -base64 32`). The backend does not start without it. Changing it logs everybody out. |
| `TECHGAUGE_ADMIN_EMAIL`, `TECHGAUGE_ADMIN_PASSWORD` | Only for the first start | The first technical administrator, created when no administrator is active. The password is temporary and must be changed at the first login. Remove both once the account exists. |
| `JAVA_TOOL_OPTIONS` | No | JVM settings. The image sets `-XX:MaxRAMPercentage=75`, so the container's memory limit sets the heap. Without a limit the heap is 75% of the host's memory, so the environment should set a memory limit for the backend. |

The frontend image has one setting:

| Variable | Default | Meaning |
|---|---|---|
| `TECHGAUGE_BACKEND_URL` | `http://backend:8080` | Where nginx forwards `/api/`, without a path. nginx looks the name up every 10 seconds with the container's DNS server, without search domains, so give the name as that DNS knows it (for example a fully qualified service name). |

In a real environment the values come from its secret store, never from a file in the repository. Environment
variables can be read by anyone who may inspect the containers (`docker inspect`): limit that access, and remove the
first administrator's password once the account exists. Anyone with access to the Docker socket or `docker inspect` can read every secret, so that access must be limited to operators.

### 2.1 The application's database role

The application runs as a restricted database role (`DB_APP_USERNAME`), not as the owner of the tables. Liquibase runs as
the owner (`DB_USERNAME`) and, in migration 023, grants the role: read and write on every table and sequence, except
`audit_log`, which it can read and add to but not update, delete from or truncate (refused with SQLSTATE `42501`); and
nothing on Liquibase's own tables (`databasechangelog`, `databasechangeloglock`). Tables that the owner creates later are
usable without a new grant. A table that must be append-only needs its own `REVOKE` in its migration.

The role is created outside Liquibase, because a role belongs to the whole database server and needs a password, and no
changeset holds a password. Create it before the first start of a version that includes migration 023. Without it the
migration halts, and the backend does not start, with a message naming the role.

- **New Docker Compose database** (`compose.yaml`, `compose.production.yaml`): nothing to do. `db/init/10-create-app-role.sh`
  creates the role from `DB_APP_USERNAME` and `DB_APP_PASSWORD` when the database volume is first created. The official
  image runs it only on an empty volume.
- **Existing database, an existing Compose volume or any other environment**: run this once as the owner or a
  superuser, then set `DB_APP_USERNAME` and `DB_APP_PASSWORD` and deploy. The order is: create the role, set the two
  variables, deploy.

```sql
CREATE ROLE "techgauge_app" WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION PASSWORD '<password>';
```

  Do not make the role a member of the owner role or give it any other privilege; migration 023 grants what it needs.
  In `psql`, `-v name=techgauge_app -v password=...` with `:"name"` and `:'password'` quotes both safely.
  If the database service does not allow the owner to run `ALTER DEFAULT PRIVILEGES`, tell the maintainers (open question Q-10).
- **The role's name is fixed once migration 023 has run.** Liquibase substitutes `${appRole}` into the changeset before it
  computes the checksum (expected from how Liquibase handles changelog parameters; not verified by a test), so a different
  `DB_APP_USERNAME` afterwards would most likely fail checksum validation, and the grants would not move to the new role
  in any case. To rename the role, run `ALTER ROLE "old" RENAME TO "new"` in the database and change `DB_APP_USERNAME` to
  the new name in the same deployment (the checksum may still need attention; ask the maintainers).
- **On PostgreSQL 14 or older**, `PUBLIC` has `CREATE` on the schema `public`, so the role could create tables. Run
  `REVOKE CREATE ON SCHEMA public FROM PUBLIC;` as well. From PostgreSQL 15, and in the pinned image (18), it is already so.
- **Limit**: the protection holds against SQL injection or bugs on the application's datasource connection. It does not
  protect against anyone who holds the owner's or a superuser's credentials (a database administrator, or the PostgreSQL
  image's `POSTGRES_USER`, which is a superuser), nor against anything that can read the backend's environment (code
  execution in the backend, `docker inspect`): the backend container holds `DB_USERNAME` and `DB_PASSWORD` for Liquibase,
  so they can change the audit log. The append-only protection stops changes and deletion, but not forged inserts through the application's connection (a row with any actor). Running the migrations as a separate job would remove the owner's password from the
  backend; that is a possible later improvement, not decided.

## 3. Network and HTTPS

- Only the frontend's nginx is reachable by users. The backend and the database are reachable inside the environment only.
- HTTPS is ended in front of nginx by the environment's proxy or load balancer. The application is not offered over plain HTTP: the refresh token cookie is `Secure`, so login only lasts over HTTPS (browsers make an exception for `http://localhost`). The proxy redirects HTTP to HTTPS, and nginx's port is reachable only from the proxy (a network rule). The proxy also adds `Strict-Transport-Security`, which only it can send correctly: `max-age` of at least one year, `includeSubDomains` only if every subdomain is HTTPS, and `preload` is a separate decision.
- The backend trusts no `X-Forwarded-*` headers, and nginx adds no `X-Forwarded-*` headers and passes on what it receives. If forwarded headers are ever trusted, nginx must overwrite them. Nothing in the backend uses the client's address or scheme, so the audit log has no client addresses; adding them would need forwarded headers from trusted proxies only.
- A restarted or recreated backend with a new address is found within 10 seconds, without restarting nginx. Until then, or without a backend, a request gets its 503 after the 5-second connect timeout; responses may take up to 60 seconds.
- Errors of nginx itself on `/api/` are problem details, like the backend's: 503 when the backend cannot be reached (also for nginx's 502 and 504), 413 for a request over 1 MB. The backend's own responses pass unchanged. The 1 MB body limit is enforced only by nginx; the backend has no limit of its own, so the backend port must never be published directly.
- The request ID (`X-Request-Id`) passes through nginx. The backend accepts a valid incoming ID and otherwise makes a new one.
- nginx adds to the frontend's files: `Content-Security-Policy` (`default-src 'self'`, no inline scripts or styles, no framing), `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy` and `Permissions-Policy`. API responses keep the headers of Spring Security.
- Caching: built files under `/assets/` have the content's hash in their names and are kept for a year; `index.html` is always revalidated (`no-cache`), so a new release loads at once.

## 4. Health checks

Inside the environment, on the backend directly (port 8080). nginx does not forward `/actuator` and answers 404.

| Path | Use | Meaning |
|---|---|---|
| `/actuator/health/liveness` | Restart the container when it fails | The application itself runs. Stays 200 without the database. |
| `/actuator/health/readiness` | Send requests only when it succeeds | It can serve requests, its database included. 503 without the database. |
| `/actuator/health` | Overview | Both, and the disk space. |

Each answers with the status only. The backend image has no curl or wget; the Compose stack asks with bash
(`compose.production.yaml`). The frontend has no health check of its own: nginx answering `/` is enough.

On shutdown, Spring Boot finishes requests that are running for up to 30 seconds (`server.shutdown=graceful`,
`spring.lifecycle.timeout-per-shutdown-phase=30s`). Give the container more than that before it is stopped forcibly
(`stop_grace_period: 40s` in the stack). The backend runs as the container's first process, so it receives the stop
signal itself.

## 5. The production-like stack

`compose.production.yaml` runs PostgreSQL, the backend and the frontend together, built from the repository, to try a
release the way it runs in production:

```sh
docker compose -f compose.production.yaml up -d --build
# http://localhost:8088 (TECHGAUGE_PORT changes the port)
docker compose -f compose.production.yaml down        # keeps the stack's data
docker compose -f compose.production.yaml down -v     # deletes the stack's data
```

- It reads `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_APP_USERNAME`, `DB_APP_PASSWORD`, `TECHGAUGE_JWT_SECRET` and the first administrator's variables from `.env`. It fails at once, naming the variable, when a required one is missing.
- It has its own project (`techgauge-production`) and database volume, so development data is not touched. It loads no development data, so the first administrator is the only account.
- The backend starts when the database is healthy, and nginx when the backend is ready.

It is not the production deployment: the environment (the orchestrator, HTTPS, the database service, backups) is
still to be decided (architecture §16).

## 6. Continuous integration

`.github/workflows/backend.yml` (Step 54, AUD-13) runs on GitHub for every push to `main` and every pull request that
changes `backend/**`, `frontend/Dockerfile`, `frontend/.dockerignore`, `frontend/nginx/**`, `compose.production.yaml` or
the workflow itself. The frontend's own checks are in `frontend.yml`.

| Job | What it does |
|---|---|
| `build-test` | `./gradlew build` in `backend/` on Java 25 (Temurin, Gradle cache): all tests, Testcontainers included, on the runner's Docker. A failed run uploads the test reports (`backend-test-reports`, kept 7 days). |
| `images` | Builds the backend and frontend images with `docker build` and checks `compose.production.yaml` with `docker compose config`, using dummy values (no `.env` in the repository). |

- Nothing is published: the images are built only to prove that they build, are tagged `:ci`, and are not pushed; there is no registry login.
- The workflow has read-only access to the repository (`contents: read`), uses no secrets and only GitHub's own actions (`checkout`, `setup-java`, `upload-artifact`). The tests generate their own login key.
- A newer run on the same branch or pull request cancels the one still running.
- Actions are pinned by commit SHA, with the release tag in a comment. Dependabot (`.github/dependabot.yml`, github-actions only) opens a weekly pull request for them; it runs CI and must be green before merging.
- A change to the frontend's source alone does not start it (`frontend.yml` builds that); a change that only breaks the frontend image's build through the source is therefore found when the image is next built.

## 7. Logs

Every line carries the request ID. Log lines contain IDs and codes, never personal data or secrets (architecture §13).
The database server's own log can contain refused values; configure it accordingly (Step 57).
