# Digital University

## Product

We build Digital University. Students and teachers track course enrollments.
This is the existing university backend, refactored as one modular monolith:
one Java 21 / Spring Boot 3.4 program and one PostgreSQL database.

The Gradle build has two modules:

- `domain`: enrollment identifiers, sealed statuses, transition policy, rules,
  domain exceptions and the outbound approval port. No Spring or persistence dependency.
- `application`: REST DTOs and handlers, configuration, services, JPA persistence,
  the RestClient adapter, static frontend and existing user/course profiles.

HTTP and persistence adapters depend on the domain. The external systems are
PostgreSQL and the approval HTTP system. The approval adapter could become a
separate service later; this repository does not introduce another backend.

```mermaid
flowchart LR
  Browser --> API[REST handlers and JWT security]
  API --> Service[Enrollment service]
  Service --> Domain[Domain policy and rules]
  Service --> JPA[JPA adapter]
  JPA --> DB[(PostgreSQL)]
  Service --> Port[Domain approval port]
  Port --> Client[RestClient adapter]
  Client --> Approval[External approval system]
```

### Build and run

Java 21 is required. Use the Gradle 8.14 wrapper; no system Gradle is needed.
The project uses Gradle at the owner's request; the course checklist's Maven
commands are replaced with the wrapper commands below.

In IntelliJ, unlink any previous Maven import, open the root `settings.gradle`
as a Gradle project and let both modules synchronize. Use Java 21 for the Gradle
JVM. Start the `bootRun` task from the root project, or run
`kz.digitaluniversity.digital_university.config.DigitalUniversityApplication`
with the `digital-university.application.main` module classpath.

Run verification against a **dedicated** PostgreSQL 16 test database:

```powershell
java -version
$env:TEST_DB_URL = 'jdbc:postgresql://localhost:5432/digital_university_test'
$env:TEST_DB_USERNAME = 'postgres'
$env:TEST_DB_PASSWORD = '<local test database password>'
.\gradlew.bat clean build
```

`./gradlew test` runs both modules' tests; `./gradlew build` verifies and packages them.
On Windows use `gradlew.bat` instead of `./gradlew`.
The tests DELETE their rows, never DROP tables. The rollback count test runs
outside a test transaction. Unit/MVC/socket tests need no database; full verification
also boots the application, validates Flyway/JPA and checks PostgreSQL rollback.

Set local environment variables in your terminal (no `.env` is loaded or committed):

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:CSS_DB_URL = 'jdbc:postgresql://localhost:5432/digital_university'
$env:CSS_DB_USER = 'css'
$env:CSS_DB_PASSWORD = '<local database password>'
$env:CSS_JWT_SECRET = '<random value of at least 32 UTF-8 bytes>'
$env:CSS_DEV_STUDENT_PASSWORD = '<student demo password>'
$env:CSS_DEV_TEACHER_PASSWORD = '<teacher demo password>'
$env:APP_DOWNSTREAM_BASEURL = 'http://localhost:8090'
$env:FRONTEND_ORIGIN = 'http://localhost:5173'
.\gradlew.bat bootRun
```

`.env` files are not loaded automatically; set these values in the process
environment.

The `dev` profile binds the downstream timeout to `2s`. The isolated configuration
test loads this YAML without opening a socket. `PORT` defaults to 8080.
Frontend: [local page](http://localhost:8080/).
OpenAPI: [Swagger UI](http://localhost:8080/swagger-ui.html).
Health: [health](http://localhost:8080/actuator/health).

## Core item

`Enrollment` records one user's registration for one course. The business key is
`userId:courseId`; repeating it is a domain `DuplicateEnrollment`, HTTP 409,
and preserves the original row. User/course profiles are reference data. Authenticated
students and teachers can browse courses at `/api/v1/courses`; teachers can create
and edit courses and list/create user profiles through `/api/v1/courses` and
`/api/v1/users`. `/api/me` supplies the signed-in user's profile ID, name, email,
and authorities so the frontend can create a student's enrollment without asking
them to look up their database ID. For a clean local database, create demo course
data yourself after Flyway boots:

```sql
INSERT INTO users(email,name,user_type)
VALUES ('demo@example.test','Demo student','STUDENT') RETURNING id;
INSERT INTO courses(name,description)
VALUES ('Java 21','Enrollment demonstration') RETURNING id;
```

These are reference profiles, separate from the in-memory `student` / STUDENT and
`teacher` / TEACHER demo logins (BCrypt, passwords from the environment). Publicly
registered accounts are stored in `users`; their password hashes use the existing
V2 `password_hash` column. Public registration always assigns STUDENT.

`EnrollmentId` is a record rejecting null/blank. `EnrollmentStatus` is sealed with
ENROLLED, STUDYING, COMPLETED and FAILED variants. `EnrollmentTransitionRule`
checks the policy and `EnrollmentStopRule` requires a user and course.
The chain is wired in configuration and injected into the transactional service.
Services return domain records; controllers return response records, never entities.

### API and roles

| Request | STUDENT (junior) | TEACHER (senior) |
| --- | --- | --- |
| `GET /api/v1/courses` | Read | Read |
| `GET /api/v1/courses/{id}` | Read | Read |
| `POST /api/v1/courses` | 403 | Create |
| `PATCH /api/v1/courses/{id}` | 403 | Update |
| `GET /api/v1/users` | 403 | Read |
| `POST /api/v1/users` | 403 | Create |
| `PATCH /api/v1/users/{id}` | 403 | Update |
| `POST /api/v1/enrollments` | Create | Create |
| `GET /api/v1/enrollments/{uuid}` | Read | Read |
| `POST /api/v1/enrollments/{uuid}/start` | 403; service not called | ENROLLED → STUDYING |

Create body: `{"userId":1,"courseId":1}`. Success is 201 with Location.
GET uses a surrogate UUID, never the business key. Invalid fields return 400
VALIDATION, missing rows 404 NOT_FOUND, duplicate registration 409 DUPLICATE.
Forbidden transitions return 409 CONFLICT. Enrollments have no list, PUT, PATCH
or DELETE routes. The actor of `/start` comes from the authenticated username.

`POST /api/v1/auth/login` accepts a demo login or registered email as `username`
(or `email`), plus `password`. `POST /api/v1/auth/register` accepts `name`, `email`
and `password`, creates a STUDENT account, and returns 201. Duplicate emails return
409. The auth endpoints also accept the legacy `/auth/login` and `/auth/register`
paths. Any Authorization header is ignored on these public POSTs.

Both endpoints return `accessToken`, `tokenType: Bearer`, `expiresIn: 900`.
HS256 tokens have issuer `digital-university`, username subject and a `roles`
array without the ROLE_ prefix. `GET /api/me` returns `userId`, `username`, display `name`, `email`, and
`authorities`; accounts without a linked profile have a null `userId`.
Login and registration are public; the API is stateless with no form login or
HTTP Basic. CORS allows the configured `FRONTEND_ORIGIN`, defaulting
to `http://localhost:5173`. A Vite frontend must call the backend at
`http://localhost:8080` or proxy `/api` to it; a relative `/api` URL otherwise
targets the Vite server itself.

Every failure is `code`, `message`, `correlationId`. Unknown username/wrong password:
401 UNAUTHENTICATED, `bad username or password`. Missing/bad JWT: 401
UNAUTHENTICATED, `valid token required`. Junior `/start`: 403 FORBIDDEN,
`not allowed for your role`. Unexpected bugs return 500 INTERNAL with a generic
message and no exception details. Only health/info Actuator endpoints are exposed;
env, beans, heapdump, shutdown and metrics return 404.

The page keeps the JWT in one JavaScript variable. It shows identity from `/api/me`,
HTTP/status/error results and the 15-minute lifetime. It never displays/stores the
token. Logout clears it and immediately calls `/api/me` to demonstrate 401.
Switch users by logging out and signing in again.

### Persistence and migration

Flyway owns the schema; Hibernate uses `ddl-auto: validate`.
V1 and V2 remain byte-for-byte unchanged. V3 adds the UUID primary key,
preserves the old numeric ID as `legacy_id`, adds a UNIQUE business key, and
adds an optimistic version. The existing status CHECK and foreign keys remain.
Migration intentionally fails if existing rows share a user/course pair; inspect
and resolve those business duplicates before applying V3. It never deletes them.
Existing clients must switch from numeric enrollment IDs and old routes to the API above.

### Downstream

The required call is `POST <app.downstream.base-url>/enrollment-approvals` with
`enrollmentId`, target `status` and authenticated `actor`. A successful 2xx approves
the transition. It runs **before** changing the row, once, without retries.

| Downstream result | Enrollment row | Caller result |
| --- | --- | --- |
| 2xx | New status | 200 |
| Timeout, connection failure, 429 or 5xx | Unchanged | 503 DOWNSTREAM, `downstream unavailable` |
| Other 4xx | Unchanged | 422 DOWNSTREAM_REJECTED, `downstream rejected the request` |

Both connect/read timeouts use the bound Duration. Tests lock the required-call
choice, including database state after failure, a real JDK HttpServer sleeping
one second versus a 200ms client timeout (no Spring), and one fast 503 call.
The external approval system must be available for a successful senior action.
In `prod`, `APP_DOWNSTREAM_BASEURL` may be omitted or left empty. The application
then starts normally, so health, login, registration, courses and enrollment
create/read remain available. Starting an enrollment returns 503 DOWNSTREAM and
leaves the row unchanged until a real approval service is configured. No approval
is fabricated and no outbound call is made while the URL is absent. An invalid
non-empty URL still fails configuration validation.
The database lock prevents simultaneous `/start` requests from approving twice.

The highest-precedence correlation filter accepts a bounded safe incoming
`X-Correlation-Id` or creates one, echoes it, and stores it in MDC. Error handlers
and the outbound adapter reuse it. Completion logs include
`correlationId=%X{correlationId:-}` and no request payload, credentials or tokens.

### Docker and delivery

The root Dockerfile copies the wrapper, build scripts and source, builds one
executable jar, then runs a JRE as user `app`. Database tests run in CI before
deployment; image packaging runs `:application:bootJar`, which does not execute
database tests.

```powershell
docker build -t digital-university .
docker run --rm -p 8080:8080 -e SPRING_PROFILES_ACTIVE=dev `
  -e CSS_JWT_SECRET -e CSS_DEV_STUDENT_PASSWORD -e CSS_DEV_TEACHER_PASSWORD `
  -e FRONTEND_ORIGIN `
  -e CSS_DB_USER -e CSS_DB_PASSWORD `
  -e CSS_DB_URL=jdbc:postgresql://host.docker.internal:5432/digital_university `
  -e APP_DOWNSTREAM_BASEURL=http://host.docker.internal:8090 digital-university
```

Verify health is 200/UP and env is 404 on this local container before deploying.
The `verify` CI job runs for every push/PR with Temurin 21 and PostgreSQL 16,
executes `./gradlew --no-daemon clean build`, builds the image and checks container health/env.
The dependent `deploy` job runs only for a green push to main and calls the
GitHub secret `RENDER_DEPLOY_HOOK`; PRs stop at verification.

On Render use one Docker web service and one PostgreSQL database. Disable
Render auto-deploy; the CI job is the only deployment trigger. Render sets PORT.
Configure these names in the dashboard, with no values committed:
`SPRING_PROFILES_ACTIVE=prod`, `CSS_DB_URL` (internal jdbc:postgresql URL, no
password in URL), `CSS_DB_USER`, `CSS_DB_PASSWORD`, `CSS_JWT_SECRET`,
`FRONTEND_ORIGIN`. Set `APP_DOWNSTREAM_BASEURL` only when a real approval service
is available; omit it otherwise. Production
demo login also needs operator-provided
`CSS_STUDENT_PASSWORD_HASH` and `CSS_TEACHER_PASSWORD_HASH` (BCrypt), which
provision the in-memory demo roles. Registered accounts are stored in `users`.

Deployment has not been performed by this refactor. Public backend/frontend URL:
not configured. Production database creation date: not supplied. Record both
after provisioning, then verify public health 200/UP, env/heapdump 404 and both
roles from the hosted page. After this check, freeze features until the defense:
bug fixes, failing-test repairs, configuration boot fixes and documentation only.

## Status table

| From | To | Allowed | Result / business reason |
| --- | --- | --- | --- |
| ENROLLED | STUDYING | Yes | Student begins learning; senior-locked API action. |
| STUDYING | COMPLETED | Yes | Learning result is finalized. |
| ENROLLED | COMPLETED | No | Registration cannot replace the required learning stage. |
| COMPLETED | STUDYING | No | A completed attempt preserves its result; reopening would mix attempts. |

The same four rows are covered with `@ParameterizedTest` / `@CsvSource`.
The existing FAILED outcome remains an allowed terminal outcome from STUDYING;
it has no additional REST endpoint.

## Forbidden — why

The learning stage cannot be skipped and completed attempts cannot be reopened.
Domain policy throws IllegalStateException instead of returning an ignorable boolean.
No new product, additional backend, third role, account migration, or destructive
rewrite of applied migrations is introduced.

Work stays on a Git branch with reviewable commits. Link the real Jira story IDs
in your PR title and add the lab checklist; no Jira ID or deployment result is invented.
