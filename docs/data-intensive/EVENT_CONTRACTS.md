# JSON event contract and additive evolution

Business topics remain `university.enrollment.v1` and `university.learning.v1`. Kafka keys
are decimal enrollment IDs. Values are JSON strings encoded as UTF-8 by StringSerializer;
StringDeserializer decodes them before UniversityEvent.parse and business processing.
HTTP JSON bodies are independently decoded by Spring MVC into request DTOs. A successful
Academic transaction writes a new UniversityEvent JSON into its own outbox. The relay,
not the HTTP thread, publishes it.

| Field | Required / type | Meaning and validation |
|---|---|---|
| eventId | Required canonical UUID string | Immutable delivery identity, scoped by each local inbox |
| schemaVersion | Required integer, exactly 1 | Contract major version; unknown versions rejected |
| eventType | Required string | EnrollmentCreated / EnrollmentStatusChanged / LearningCompleted |
| occurredAt | Required ISO instant string | Diagnostics; not a cross-topic ordering clock |
| enrollmentId | Required positive integer | Enrollment business key |
| userId | Required positive integer | Student ID, checked against local source-derived identity where applicable |
| courseId | Required positive integer | Course ID, likewise checked |
| status | Required string | Created→ENROLLED; status-changed→STUDYING/COMPLETED/FAILED; learning-completed→COMPLETED |
| correlationId | Optional string or null | Additive metadata; when present nonblank and at most 128 characters |

Numeric strings/fractional IDs are not coerced. Numeric/boolean values for textual fields
are rejected through an explicit Jackson coercion policy. Topic/type mismatches and
malformed JSON fail permanently. Optional metadata never supplies missing business identity.

Unknown fields are explicitly ignored by the current reader. They are not preserved on
decode/re-encode. `correlationId` demonstrates schema evolution; this change does **not**
claim a distributed tracing system or propagation through every derived event.

```json
{"eventId":"4960303b-1f55-4ebd-9aad-b09fe3dfde3c","schemaVersion":1,"eventType":"LearningCompleted","occurredAt":"2026-12-10T00:00:00Z","enrollmentId":1,"userId":2,"courseId":3,"status":"COMPLETED","correlationId":"defense-demo"}
```

Certificate checks the enrollment identity and completed status against its local
registry before issuing a certificate. A correctly formatted payload alone is insufficient.

A reader can accept old events without `correlationId`. Older readers that ignore unknown fields
can still process the original business fields. Changing the required identity fields,
their types or the meaning of a status would require a separate compatibility plan.
