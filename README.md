# Digital University

## Product

We build Digital University, a flexible IT education platform combining online learning with in-person assessment. Students and instructors track a student's course enrollment (`Enrollment`) and its status.

The platform is designed for studying theory, completing assignments, and collaborating on projects online. Exams, project defenses, and activities requiring physical presence take place in person.

The current application uses JDBC for users, courses, and enrollments, and Flyway for migrations. JPA entity annotations and Hibernate schema validation are still present. This does not yet satisfy all Lab 3 restrictions and requirements.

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
and JDBC mappings: generated `BIGINT` identifiers, required fields, enrollment foreign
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
being a no-op, JDBC user/course persistence, round-trip persistence of both user types,
JDBC enrollment persistence, and
database rejection of unknown statuses and missing user/course references.

## Creating users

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

## Enrollment JDBC repository

`EnrollmentRepository` uses `JdbcTemplate` with SQL parameters. `save()` inserts a
new enrollment when its id is null, and updates an existing row when an id is present.
Changing status therefore preserves the enrollment id and does not create another row.
An update of a missing enrollment throws an exception.

`findById()`, `findAll()`, `findAllByUserId()`, and `findAllByCourseId()` read the user,
course, and status through a single joined query. Unknown status or user type text is
rejected by the enum mappers. Status changes retain the service's transaction boundary
and domain transition checks.
