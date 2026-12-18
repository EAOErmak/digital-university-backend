# Data ownership and schema guide

The source of truth for exact columns, nullability, constraints and indexes is each
service's Flyway migrations. Run `python scripts/data_intensive.py inventory` on the local stack to inspect the live schemas.
The inventory records PostgreSQL version and transaction isolation from each real DB.
Application schemas are not shared; an operator inspecting several DBs does not create
a runtime cross-service dependency.

| Owner | Main relations | Local integrity / access pattern |
|---|---|---|
| Academic | users, courses, enrollments | users/courses have identity PKs; enrollment has local user/course FKs and known-status CHECK; canonical email uniqueness; user/course histories ordered by ID |
| Academic | outbox, inbox | Outbox sequence PK, unique event ID, nonnull topic/key/payload; partial sequence index for pending rows; inbox event-ID PK |
| Learning | learning_plans, inbox, outbox | enrollment_id PK; nonnull user/course/status; known-status CHECK; identity/lifecycle verified in local transaction |
| Certificate | enrollment_registry, certificates, inbox, outbox | Source-derived enrollment PK/identity/status; certificate UUID PK and UNIQUE(enrollment_id); verified local identity used for issuance |
| Notification | notifications, inbox, outbox | Identity PK, UNIQUE(event_id), nonnull enrollment/user/message, IN_APP channel default; enrollment lookup index; notices are informational |

The shared messaging migration creates outbox/inbox schemas in each service, even
though only Academic and Learning produce normal business events. A framework DLT
publication by another consumer is not another domain-event producer workflow.

There is deliberately no unique (user_id,course_id) enrollment constraint: separate
enrollments are allowed. Repeating an HTTP create request can create another enrollment.
Event deduplication does not introduce a command idempotency contract.

## New indexes

- Academic V4: `enrollments(user_id,id)` and `enrollments(course_id,id)` match the
  corresponding repository filters and `ORDER BY id`.
- Notification V3: `notifications(enrollment_id)` matches ReadController.
- Existing Learning PK and Certificate enrollment uniqueness already support their
  lookups; no redundant secondary indexes are added there.
- The index experiment uses an isolated four-column synthetic enrollment-shaped table;
  it has no fake business FKs and does not publish events. It is not 100k real enrollments.

## Additional lab data

`di_lab` inside Academic holds explicitly named benchmark/replication/deadlock probes.
It is operator teaching data, not another service's business tables. The Certificate
lab sequence counts attempted failing inserts across rollbacks: sequences are
nontransactional, so its four observed increments measure initial attempt plus retries.

The physical standby copies the **whole Academic cluster**, including its public and
lab schemas. It does not copy the other three service databases and owns no independent
business decisions.

Each partition node owns `enrollment_read_model(enrollment_id,user_id,course_id,status,shard_id)`.
These are separate PostgreSQL instances and volumes on the same Docker host, sharing
the host's failure domain; no multi-machine fault tolerance is implied.
Its PK and positive-ID/status/shard CHECKs are local. A local `(course_id,status)` index
supports aggregation. The Java router supplies the placement rule and verification;
there is no global FK, global index, cross-node atomic commit or automatic resharding.
The source is an operator-exported point-in-time Academic snapshot with IDs and status only.
