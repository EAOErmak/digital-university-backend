# Digital University

## Product

We build Digital University, a flexible IT education platform combining online learning with in-person assessment. Students and instructors track a student's course enrollment (`Enrollment`) and its status.

The platform is designed for studying theory, completing assignments, and collaborating on projects online. Exams, project defenses, and activities requiring physical presence take place in person.

The current application uses Spring Data JPA for users, courses, and enrollments, Hibernate for persistence and schema validation, and Flyway for migrations. This does not yet satisfy all Lab 3 restrictions and requirements.

Technologies: Java 21, Gradle, Spring Boot, and PostgreSQL. The assignment's Maven verification command is not currently supported by this Gradle project.

## Core item

The core item is `Enrollment`: one student's registration for a specific course offering. For example, a student's enrollment in “Introduction to Programming, Fall 2026.”

The three main Java types are:

- `EnrollmentStatus` — the enumeration of enrollment statuses.
- `EnrollmentPolicy` — the rules governing status transitions.
- `EnrollmentRule` — the configured checks used by the enrollment service.

Lab 3 also requires an `EnrollmentId` that rejects null and blank values; this domain type and its validation tests are still pending.

The statuses are:

- `ENROLLED` — the student is registered for the course.
- `STUDYING` — the student has started learning.
- `COMPLETED` — the student has successfully completed the course.
- `FAILED` — the student has failed the course; this is a terminal status.

`EnrollmentPolicy.move(from, to)` returns the target status for an allowed transition and throws `IllegalStateException` for a forbidden transition. Allowed transitions are `ENROLLED` → `STUDYING` and `STUDYING` → `COMPLETED` or `FAILED`. No transition out of `COMPLETED` or `FAILED` is allowed. The four rows below are the required Lab 3 examples; a separate test covers the additional `FAILED` outcome.

At this stage, the method validates only the order of statuses. Checking grades, assignment completion, and in-person assessment results is planned for future development.

## Status table

| From | To | Allowed | Result |
| --- | --- | --- | --- |
| `ENROLLED` | `STUDYING` | Yes | Returns `STUDYING`: the student begins learning. |
| `STUDYING` | `COMPLETED` | Yes | Returns `COMPLETED`: completion is a valid next stage. |
| `ENROLLED` | `COMPLETED` | No | Throws `IllegalStateException`: the learning stage cannot be skipped. |
| `COMPLETED` | `STUDYING` | No | Throws `IllegalStateException`: a completed enrollment preserves the learning result; retaking the course requires a new enrollment. |

These four transitions are covered by parameterized tests in `EnrollmentPolicyTest` using `@CsvSource`. `EnrollmentServiceTest` mocks the outbound `EnrollmentRepository`, verifies saving an allowed transition, and verifies that a forbidden transition neither changes nor saves the enrollment. These unit tests use no real database or HTTP endpoint.

Check the Java version:

```bash
java -version
```

Java 21 is required. Configure the dedicated PostgreSQL test database as described below, then run tests from the project root:

```bash
.\gradlew.bat test
```

The implementation is ready when all tests pass and the command exits with code `0`. This README defines the requirements; it does not certify that the tests have been run or passed.

## Forbidden — why

1. **`ENROLLED` → `COMPLETED`**. Registering for a course does not mean mastering it. This transition would allow the course to be marked as completed without going through the learning stage.
2. **`COMPLETED` → `STUDYING`**. A completed enrollment records the result of a specific course attempt. Reopening it would mix the previous attempt with a new one. Retaking the course requires a new `Enrollment`.

The project uses one Git repository throughout the semester. The lab submission requires the implementation, this README, passing tests, and a commit with a meaningful message.

## Database migrations

The application uses Flyway for PostgreSQL migrations. Flyway is explicitly
forbidden by the Lab 3 assignment, so this setup does not satisfy that restriction.
The project currently builds with Gradle; use the wrapper commands below.

`src/main/resources/db/migration/V1__create_university_tables.sql` creates `users`,
`courses`, and `enrollments` in an empty database. The schema matches the current entity
and JPA mappings: generated `BIGINT` identifiers, required fields, enrollment foreign
keys, and a status check for `ENROLLED`, `STUDYING`, `COMPLETED`, and `FAILED`.
The user type check permits `STUDENT` and `TEACHER`.

Set the existing local `.env` values `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` to an
empty PostgreSQL database, then start the application from the project root:

```powershell
.\gradlew.bat bootRun
```

Flyway applies V1 before Hibernate validates the entity mappings. Hibernate no longer
creates or updates tables (`ddl-auto=validate`), and `HIBERNATE_DDL_AUTO` is no longer
used. Flyway records successful migrations in `flyway_schema_history`; subsequent
starts do not reapply V1. Automatic baselining is disabled: a non-empty schema without
Flyway history is rejected. For the demonstration, create a fresh database yourself
before starting the application.

For the next schema change, add `V2__describe_the_change.sql` in the same directory,
then V3, and so on. Do not edit a migration after it has been applied; Flyway validates
its checksum. Do not put database passwords in migration files or commit `.env`.

### PostgreSQL tests

Tests use a separate database and do not import the application's `.env`. Create an
empty test database once with a PostgreSQL account that can create tables:

```sql
CREATE DATABASE digital_university_test;
```

Configure the test connection and run the full test suite:

```powershell
$env:TEST_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/digital_university_test'
$env:TEST_DB_USERNAME = 'postgres'
$env:TEST_DB_PASSWORD = 'your-local-test-password'
.\gradlew.bat test
```

The default test connection is the URL above with local `postgres` / `postgres`
credentials. Always point `TEST_DB_URL` at a dedicated test database. The tests check
application startup with Hibernate validation, migration history, a second migrate
being a no-op, JPA user/course persistence, round-trip persistence of both user types,
JPA enrollment persistence, and
database rejection of unknown statuses and missing user/course references.

## Creating users

`POST /user` is now restricted to `TEACHER` tokens. It creates a profile without login
credentials; use `/auth/register` to create an account that can sign in.

`POST /user` requires an explicit `userType` (`STUDENT` or `TEACHER`), a nonblank name,
and a nonblank email. Missing required values or an unknown user type return HTTP 400.
For example:

```json
{
  "name": "Dana",
  "email": "dana@example.test",
  "userType": "STUDENT"
}
```

The role is stored in `users.user_type` and returned by both user read methods.

## JPA repositories

`UserRepository`, `CourseRepository`, and `EnrollmentRepository` extend Spring Data
`JpaRepository` with `Long` identifiers. Hibernate persists new entities and merges
detached entities on `save()`; use the returned entity when saving. Generated ids,
string enum mappings, and the existing Flyway schema remain unchanged.

All three `findAll()` methods return records ordered by id. Enrollment lookups
(`findById()`, `findAll()`, `findAllByUserId()`, and `findAllByCourseId()`) use an
entity graph to load the user and course together with each enrollment. Filtered
lists are also ordered by enrollment id.

Status changes retain the service's transaction boundary and domain transition
checks. Updating an enrollment preserves its id and does not insert another row.
`JpaRepositoryPersistenceTests` verifies generated identifiers, updates, ordered and
filtered reads, related entities outside a transaction, and persisted status changes
and rejected transitions. JDBC is used only in integration tests to inspect stored
values and verify database constraints independently of JPA.


## Authentication and authorization

The API uses Spring Security's JWT resource server support (no custom JWT filter).
`AuthController` exposes registration and login, `AuthService` checks credentials
and stores BCrypt password hashes, and `JwtService` signs HS256 access tokens.
`SecurityConfig` verifies token signatures, expiration, and issuer, then maps the
`role` claim to Spring authorities. The JWT subject is the user's database id.
See the [Spring Security JWT documentation](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html).

### Local setup

Add a random `JWT_SECRET` of at least 32 UTF-8 bytes to the local `.env` (never
commit it). For example, generate a value in PowerShell:

```powershell
[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

Copy the generated string into `.env` as `JWT_SECRET=...`, then run
`.\gradlew.bat bootRun`. The application deliberately refuses to start without
a sufficiently long secret. Tests supply their own test-only secret.

Flyway V2 adds a nullable `password_hash` and a unique index on normalized email.
Existing emails are trimmed and lowercased. If existing records share the same
normalized email, resolve those duplicates manually before startup; V2 will
fail instead of deleting accounts. V1 is unchanged. Old profiles (including
ones created through `POST /user`) have no password and cannot log in. Create a
new account with another email; there is no password-reset flow in this example.

### Register, log in, and call the API

Registration always creates a `STUDENT`. There is no public role-selection field;
extra fields such as `userType` do not grant privileges. Passwords must have at
least 8 characters and at most 72 UTF-8 bytes (BCrypt's limit).

```powershell
$base = 'http://localhost:8080'
$registration = Invoke-RestMethod -Method Post -Uri "$base/auth/register" `
    -ContentType 'application/json' `
    -Body '{"name":"Dana","email":"dana@example.test","password":"MyPassword123!"}'

$login = Invoke-RestMethod -Method Post -Uri "$base/auth/login" `
    -ContentType 'application/json' `
    -Body '{"email":"dana@example.test","password":"MyPassword123!"}'

$headers = @{ Authorization = "Bearer $($login.accessToken)" }
Invoke-RestMethod -Uri "$base/course/all" -Headers $headers
Invoke-RestMethod -Uri "$base/user/$($login.userId)" -Headers $headers

$body = @{ user_id = $login.userId; course_id = 1 } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "$base/enrollment" -Headers $headers `
    -ContentType 'application/json' -Body $body
```

Both registration (HTTP 201) and login (HTTP 200) return:

```json
{
  "accessToken": "<signed JWT>",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "userId": 1
}
```

Use the token in `Authorization: Bearer <accessToken>` on subsequent requests.
Token lifetime is configured through `security.jwt.expiration-seconds` in
`application.properties`, using `JWT_EXPIRATION_SECONDS` from `.env` (default: 3600
seconds, one hour). For example, set `JWT_EXPIRATION_SECONDS=900` for 15 minutes.
The value must be greater than zero. Restart the application after changing it;
the new lifetime applies to newly issued tokens. Existing tokens keep their
original expiration. The response `expiresIn` uses the same configured value.
After expiration, log in again. Invalid credentials or an
invalid/expired token return 401; insufficient permissions return 403. Invalid
registration fields return 400; an already registered email returns 409. Password
hashes are excluded from user JSON, including users nested in enrollments.

### Permissions

| Endpoint | Access |
| --- | --- |
| `POST /auth/register`, `POST /auth/login` | Public |
| `GET /course/{id}`, `GET /course/all` | Any authenticated user |
| `POST /course` | TEACHER |
| `POST /user`, `GET /user/all` | TEACHER |
| `GET /user/{id}` | Own profile, or TEACHER |
| `POST /enrollment` | Own `user_id`, or TEACHER |
| `GET /enrollment/user/{userId}` | Own enrollments, or TEACHER |
| `GET /enrollment/course/{courseId}` | TEACHER |
| `PATCH /enrollment/{id}/status?status=STUDYING` | TEACHER |

Other routes are denied by default. Requests are stateless; there is no HTTP
session, form login, or Basic authentication. CORS permits the existing frontend
at `http://localhost:5173`, including the Authorization header and PATCH requests.

For this educational project, create the first teacher by registering normally
and then changing that account's role directly in PostgreSQL:

```sql
UPDATE users SET user_type = 'TEACHER' WHERE email = 'teacher@example.test';
```

Log in again to obtain a token with the new role. Existing tokens retain their
old role until they expire. There is no immediate token revocation, refresh-token
flow, or public endpoint for promoting users.

### Security tests

```powershell
# HTTP security tests, no database required:
.\gradlew.bat test --tests '*AuthSecurityTests'

# Full suite, using the dedicated PostgreSQL test database described above:
.\gradlew.bat test
```

The security tests use real signed JWTs and verify registration, BCrypt hashing,
login, duplicate/invalid input, role escalation rejection, own-user access,
teacher access, invalid/tampered/expired tokens, CORS, and hidden password hashes.
The authentication persistence tests also exercise V2 and credential storage in
the dedicated PostgreSQL test database.
