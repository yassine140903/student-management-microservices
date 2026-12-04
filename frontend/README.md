# Student Management – Frontend

Angular web UI for the student management microservices (`../backend`). It covers
enrollments, students, courses and departments, plus a page that runs the 12
resilience test scenarios.

This project was generated using [Angular CLI](https://github.com/angular/angular-cli) version 21.2.26
and uses standalone components, signals, Reactive Forms and Angular Material.

## Run with Docker Compose

From the repository's `backend/` directory, start the frontend and backend
services together:

```bash
docker compose up --build
```

Open <http://localhost:4200>. The frontend container serves Angular with Nginx
and proxies `/api/...` to the API gateway at <http://localhost:8080>, removing
the `/api` prefix expected by the UI. See [`../backend/README.md`](../backend/README.md)
for the API endpoint list and other service URLs.

## Run locally for development

Prerequisites: Node.js 22.12+ (or 20.19+ / 24+), npm, and the backend gateway
running at <http://localhost:8080> (see [`../backend/README.md`](../backend/README.md)).

```bash
npm install
npm start
```

Open <http://localhost:4200/>. The development server forwards `/api/...` to
the gateway and removes the `/api` prefix. Run **only one** `ng serve` for this
folder at a time: two dev servers share the `.angular/cache` folder and can
corrupt each other's pre-bundled dependencies (see
[Troubleshooting](#troubleshooting)).

## Environment configuration

| File                                        | Used by                    | `apiUrl` |
| ------------------------------------------- | -------------------------- | -------- |
| `src/environments/environment.development.ts` | `ng serve`, dev builds | `/api` |
| `src/environments/environment.ts` | production build served by Docker | `/api` |

All HTTP calls use the same-origin `/api` base URL. During development,
`proxy.conf.json` forwards requests to `http://localhost:8080` and strips the
prefix; in Docker, `nginx.conf` does the same with the `api-gateway` service.

The API has no authentication in the `dev` profile, so the UI has no login page.

## Project structure

```
src/app/
  app.config.ts        providers: router, HttpClient + interceptor, date adapter
  app.routes.ts        shell layout + one lazy-loaded route file per feature
  core/
    api/               ApiError, error interceptor, CrudService base, LoadState helper
    layout/            Shell: toolbar + responsive side navigation
    models/            TypeScript interfaces matching the backend DTOs/entities
    services/          one typed service per backend resource + NotificationService
  shared/
    components/        data table, loader, error message, empty state, async state,
                       page header
    dialogs/           confirmation dialog + ConfirmService
    forms/             validators mirroring the backend (notBlank, integer), error messages
    utils/             date helpers (yyyy-MM-dd for the API)
  features/
    enrollments/       enrollments (enrollment-service): CRUD, details from both other services
    students/          students (student-service): CRUD, filter by department, their enrollments
    courses/           courses (course-service): CRUD, filter by credits, enrolled students
    departments/       departments (student-service): CRUD, their students
    scenarios/         the 12 test scenarios with a live service status bar
    not-found/         404 page
```

Each feature folder has a `*.routes.ts` file with `''` (list), `new` (create),
`:id` (detail) and `:id/edit` (edit) routes, depending on what the API allows.

## What each screen can do

| Screen      | List | Detail | Create | Edit | Delete | Extras                                                      |
| ----------- | :--: | :----: | :----: | :--: | :----: | ----------------------------------------------------------- |
| Enrollments | ✓    | ✓      | ✓      | ✓    | ✓      | filter by status, student, course; "degraded" banner        |
| Students    | ✓    | ✓      | ✓      | ✓    | ✓      | filter by department; enrollments of the student            |
| Courses     | ✓    | ✓      | ✓      | ✓    | ✓      | filter by credits; students enrolled in the course          |
| Departments | ✓    | ✓      | ✓      | ✓    | ✓      | students of the department (delete refused while not empty) |

Every list also has a text search over all its columns. The "degraded" banner
appears when enrollment-service could not reach student-service or
course-service: enrollments are still listed, without the names.

## Building

To build the project run:

```bash
ng build
```

This will compile your project and store the build artifacts in the `dist/` directory. By default, the production build optimizes your application for performance and speed.

## Running unit tests

To execute unit tests with the [Vitest](https://vitest.dev/) test runner, use the following command:

```bash
ng test
```

## Code scaffolding

Angular CLI includes powerful code scaffolding tools. To generate a new component, run:

```bash
ng generate component component-name
```

For a complete list of available schematics (such as `components`, `directives`, or `pipes`), run:

```bash
ng generate --help
```

Formatting uses Prettier (`.prettierrc`): `npx prettier --write "src/**/*.{ts,html,scss}"`.

## Troubleshooting

- **`mat-form-field must contain a MatFormFieldControl` in the console (dev server only):**
  the Vite dependency cache is out of sync, usually after installing packages
  or running two `ng serve` at once. Stop every `ng serve`, delete the cache and
  restart, then hard-refresh the browser (Ctrl+Shift+R):

  ```bash
  rm -rf .angular/cache
  npm start
  ```

- **"Cannot reach the server. Is the backend running?":** start the API gateway
  on port 8080, or update `proxy.conf.json` to match its port.
- **Port 4200 already in use:** `ng serve --port 4300`.

## Additional Resources

For more information on using the Angular CLI, including detailed command references, visit the [Angular CLI Overview and Command Reference](https://angular.dev/tools/cli) page.
