# TechGauge frontend

React 19, TypeScript, Vite and React Router 8 (declarative mode). The decisions behind this setup are recorded in
`docs/backlog.md` (FRN section, D1-D14) and `docs/architecture.md` §7.

## Run against the local backend

1. Start PostgreSQL and the backend as described in the root `README.md`. `.env` needs `TECHGAUGE_JWT_SECRET`, and
   `TECHGAUGE_ADMIN_EMAIL` and `TECHGAUGE_ADMIN_PASSWORD` for the first administrator.
2. `npm install`, then `npm run dev`, and open http://localhost:5173.
3. Log in as the first administrator. The password from `.env` is temporary: the app asks for a new one first.

The Vite dev server forwards `/api` to http://localhost:8080. The frontend and the API therefore share one origin, and
the browser sends the refresh token cookie (`HttpOnly`, `SameSite=Strict`, path `/api/v1/auth`) to the login endpoints.
The backend's `local` profile leaves out the cookie's `Secure` flag, because the dev server uses plain HTTP.

## Commands

| Command | Purpose |
|---|---|
| `npm run dev` | Development server with hot reload |
| `npm test` | Unit and component tests (Vitest, React Testing Library) |
| `npm run build` | Type check and production build |
| `npm run lint` | oxlint. If Windows Smart App Control blocks it, use `npm run lint:docker` |

## Structure

```text
src/
├── app/        # App, routes, route guards, layout, navigation, error boundary, home, 403 and 404 pages
├── shared/     # API client, shared components and hooks; never imports from features
├── features/   # one folder per backend module: api.ts, types.ts, pages/, tests next to the code
└── test/       # test setup, fetch stubs, fixtures, renderApp
```

## Login handling

- The access token is kept in memory only. After a page load, the app restores the login with `POST /auth/refresh`.
- A 401 from any other endpoint starts one shared refresh and repeats the request once. If the login has ended, the
  login page opens and returns to the requested page afterwards.
- While a user has a temporary password, only the password change is available.
- Route guards and the navigation only shape the UI. The backend checks every request.

## Tests

Tests stub `fetch` (`src/test/fetchStub.ts`) and render the whole app with `renderApp(path)`, so they cover routing,
the login handling and the API calls together. Query elements by role and label.
