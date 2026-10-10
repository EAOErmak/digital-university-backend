# Digital University

## Product

We build Digital University, a flexible IT education platform combining online learning with in-person assessment. Students and instructors track a student's course enrollment (`Enrollment`) and its status.

The platform is designed for studying theory, completing assignments, and collaborating on projects online. Exams, project defenses, and activities requiring physical presence take place in person.

The current scope is Lab 1: defining the status transition rules for a course enrollment.

Technologies: Java 21, Maven, and Spring Boot (approved by the instructor). No database is used at this stage.

## Core item

The core item is `Enrollment`: one student's registration for a specific course offering. For example, a student's enrollment in “Introduction to Programming, Fall 2026.”

The three main Java types are:

- `EnrollmentId` — the enrollment identifier. A `null`, empty, or whitespace-only value is invalid and must cause an exception.
- `EnrollmentStatus` — the enumeration of enrollment statuses.
- `EnrollmentPolicy` — the rules governing status transitions.

The statuses are:

- `ENROLLED` — the student is registered for the course.
- `STUDYING` — the student has started learning.
- `COMPLETED` — the student has successfully completed the course.

`EnrollmentPolicy.move(from, to)` returns the target status for an allowed transition and throws `IllegalStateException` for a forbidden transition. Only the two transitions marked as allowed below are permitted; all other transitions are forbidden.

At this stage, the method validates only the order of statuses. Checking grades, assignment completion, and in-person assessment results is planned for future development.

## Status table

| From | To | Allowed | Result |
| --- | --- | --- | --- |
| `ENROLLED` | `STUDYING` | Yes | Returns `STUDYING`: the student begins learning. |
| `STUDYING` | `COMPLETED` | Yes | Returns `COMPLETED`: completion is a valid next stage. |
| `ENROLLED` | `COMPLETED` | No | Throws `IllegalStateException`: the learning stage cannot be skipped. |
| `COMPLETED` | `STUDYING` | No | Throws `IllegalStateException`: a completed enrollment preserves the learning result; retaking the course requires a new enrollment. |

These four transitions must be covered by parameterized tests in `EnrollmentPolicyTest` using `@CsvSource`. Separate tests must verify that invalid `EnrollmentId` values are rejected.

Check the Java version:

```bash
java -version
```

Java 21 is required. Run the tests from the Maven project root:

```bash
mvn -q test
```

The implementation is ready when all tests pass and the command exits with code `0`. This README defines the requirements; it does not certify that the tests have been run or passed.

## Forbidden — why

1. **`ENROLLED` → `COMPLETED`**. Registering for a course does not mean mastering it. This transition would allow the course to be marked as completed without going through the learning stage.
2. **`COMPLETED` → `STUDYING`**. A completed enrollment records the result of a specific course attempt. Reopening it would mix the previous attempt with a new one. Retaking the course requires a new `Enrollment`.

The project uses one Git repository throughout the semester. The lab submission requires the implementation, this README, passing tests, and a commit with a meaningful message.

## Database migrations (Flyway branch)

This branch adds Flyway to the existing PostgreSQL application. Flyway is explicitly
forbidden by the Lab 3 assignment, so this branch is separate from the Lab 3 submission.
The project currently builds with Gradle; use the wrapper commands below.

`src/main/resources/db/migration/V1__create_university_tables.sql` creates `students`,
`courses`, and `enrollments` in an empty database. The schema matches the current entity
and JDBC mappings: generated `BIGINT` identifiers, required fields, enrollment foreign
keys, and a status check for `ENROLLED`, `STUDYING`, `COMPLETED`, and `FAILED`.
`FAILED` is already present in the current Java enum; the Lab 1 status table above
describes the original three-status scope.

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
being a no-op, JDBC student/course persistence, JPA enrollment persistence, and
database rejection of unknown statuses and missing student/course references.
