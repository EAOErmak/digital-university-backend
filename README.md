# Digital University | Event-driven backend

A student enrolls in a course, progresses through it and earns a certificate. Four Java 21 / Spring Boot services coordinate through Apache Kafka. Each service owns a PostgreSQL database and runs its own Flyway migrations.

| Service | Local HTTP port | Data it owns | Kafka role |
| --- | ---: | --- | --- |
| Academic (`src/`) | 8080 | Users, courses, enrollments | Publishes enrollment events |
| Learning | 18081 | Learning plans | Consumes enrollment events and publishes completions |
| Certificate | 8082 | Enrollment registry and certificates | Consumes enrollment and completion events in separate groups |
| Notification | 8083 | In-app notices | Consumes both topics |

![Service ownership, event flow and optional database labs](docs/data-intensive/architecture.png)

[Diagram source](docs/data-intensive/architecture.mmd) · [Database schemas](docs/data-intensive/SCHEMAS.md) · [JSON contracts](docs/data-intensive/EVENT_CONTRACTS.md)

## Run the application

Use Docker with Linux containers, Docker Compose v2 with `--wait` support, and PowerShell. The images build the Java application using the included Gradle wrapper. Run commands from the repository root in a dedicated local environment.

```powershell
.\scripts\start.ps1 -TimeoutSeconds 480
docker compose ps
.\scripts\demo.ps1
```

The demo creates sample data, pauses Certificate, completes an enrollment, restarts Certificate and replays a completion. It checks the resulting records in all four databases and prints `DEMONSTRATION PASSED` with the enrollment ID. Other users of this Compose stack will see the temporary outage.

The broker listens on `localhost:9092` for host clients and `kafka:29092` inside Compose. Override host ports in an untracked `.env` using `ACADEMIC_PORT`, `LEARNING_PORT`, `CERTIFICATE_PORT`, `NOTIFICATION_PORT` or `KAFKA_PORT`. The bundled credentials and JWT default are public development values. Use only synthetic data on a trusted local machine.

## Follow one enrollment

1. Academic checks the transition under a database lock and writes the change and an outbox row in one transaction. Its relay publishes `EnrollmentCreated` or `EnrollmentStatusChanged` to `university.enrollment.v1`.
2. Learning updates its plan. When the plan reaches `COMPLETED`, its outbox produces `LearningCompleted` on `university.learning.v1`. Both topics use the enrollment ID as the key.
3. Certificate checks the completion against its local enrollment registry. An enrollment can have at most one certificate. Notification records in-app notices independently.

Delivery can repeat. Consumers deduplicate event IDs in their own inboxes. Separate topics can arrive in different orders. Invalid records and failures that exhaust retries go to the corresponding `.DLT` topic for inspection. A successful Academic request can precede the downstream updates.

## Verify the implementation

The Gradle suite uses JDK 21 and an isolated PostgreSQL test database.

```powershell
docker compose --profile test up -d --wait test-db
$env:TEST_DB_URL = 'jdbc:postgresql://127.0.0.1:5549/digital_university_test'
$env:TEST_DB_USERNAME = 'test_user'
$env:TEST_DB_PASSWORD = 'test_demo'
.\gradlew.bat test --no-daemon
```

Use Python 3.10+ for the following checks against the running Compose stack. Run them individually. The integration suite creates fixtures, injects invalid records and temporarily stops dependencies, including Kafka.

```powershell
python scripts/data_intensive.py health
python scripts/integration.py
python scripts/data_intensive.py inventory
python scripts/data_intensive.py queries
python scripts/data_intensive.py load --requests 300
```

## Optional replication and partitioning experiments

Run these after populating the stack with the demo and load test. The labs add an asynchronous read-only standby for Academic and two PostgreSQL nodes for a partitioned enrollment snapshot. The Java `data-lab` tool routes snapshot rows and verifies local lookups and aggregate counts. The Kafka exercise uses a separate two-partition topic.

```powershell
python scripts/data_intensive.py labs-start
python scripts/data_intensive.py replication
python scripts/data_intensive.py partitioning
python scripts/data_intensive.py kafka-partitions
```

The core stack uses one broker and one partition per business topic. All lab nodes share the host. Failover is manual and the snapshot does not track subsequent writes. Keep generated reports and exported rows local.

Stop the stack while retaining its volumes.

```powershell
docker compose -f compose.yaml -f compose.labs.yaml --profile labs --profile test down
```
