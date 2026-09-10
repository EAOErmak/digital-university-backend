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
