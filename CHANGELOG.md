# Changelog

## Unreleased

- Allow production startup without an approval URL. Keep enrollment start blocked
  with 503 and preserve the current status until the required approval is configured.

- Restore Gradle at the project owner's request, retaining both modules and all
  application changes; update the wrapper, IntelliJ setup, Docker and CI commands.

- Align the existing Digital University enrollment workflow with Java 21,
  Spring Boot 3.4 and a two-module Gradle build.
- Isolate domain rules and sealed statuses; add a validated enrollment ID.
- Add V3 for enrollment UUIDs/business-key uniqueness without rewriting V1/V2.
- Replace the old HTTP surface with create/read/start enrollment routes,
  response records, consistent errors, correlation IDs and documented responses.
- Use 15-minute HS256 JWTs, STUDENT/TEACHER authorization, BCrypt profile-based
  accounts and an in-memory-token demonstration page.
- Add required downstream approval with bounded timeouts and no request retries.
- Add Docker packaging and gated verify/deploy CI. Production provisioning and
  public deployment are still outstanding; the feature freeze has not begun.
