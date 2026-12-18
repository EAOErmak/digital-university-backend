"""Real Docker/Kafka acceptance tests. Python 3 stdlib; run after scripts/start.ps1.

Uses only the selected Compose project, creates UUID-scoped fixtures, and restores
stopped dependencies. Does not use mocked Kafka, remote database access by services,
or an audit-only port override. Run against a local demonstration stack.
"""
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from pathlib import Path
import json
import os
import subprocess
import time
import urllib.error
import urllib.request
import uuid

REPO = Path(__file__).resolve().parents[1]
OUT = REPO / os.environ.get("DI_EVIDENCE_DIR", "docs/verification")
OUT.mkdir(parents=True, exist_ok=True)
RESULTS = {"date": datetime.now(timezone.utc).isoformat(), "checks": []}
DC = ["docker", "compose"]


def command(args, data=None, check=True, timeout=90):
    p = subprocess.run(args, input=data, text=True, encoding="utf-8", errors="replace",
                       capture_output=True, cwd=REPO, timeout=timeout)
    if check and p.returncode:
        raise AssertionError(f"Command failed: {args}: {p.stderr[-2500:]}")
    return p


config = json.loads(command(DC + ["config", "--format", "json"]).stdout)
PORTS = {s: int(config["services"][s + "-service"]["ports"][0]["published"])
         for s in ["academic", "learning", "certificate", "notification"]}
RESULTS["project"] = config["name"]
RESULTS["ports"] = PORTS
RESULTS["compose_file_environment"] = os.environ.get("COMPOSE_FILE")


def api(service, path, method="GET", body=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    request = urllib.request.Request(f"http://localhost:{PORTS[service]}{path}",
        data=None if body is None else json.dumps(body).encode(), headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=25) as response:
            return response.status, json.loads(response.read())
    except urllib.error.HTTPError as error:
        return error.code, json.loads(error.read())


def wait(predicate, seconds=120):
    deadline = time.monotonic() + seconds
    last = None
    while time.monotonic() < deadline:
        try:
            value = predicate()
            if value:
                return value
        except Exception as error:
            last = str(error)
        time.sleep(.5)
    raise AssertionError(f"Timed out waiting for state: {last}")


def sql(service, query):
    return command(DC + ["exec", "-T", service + "-db", "psql", "-U", service, "-d", service,
                         "-At", "-c", query]).stdout.strip()


def check(name, **evidence):
    RESULTS["checks"].append({"name": name, "status": "PASS", **evidence})
    print("PASS:", name, flush=True)


def event(kind, enrollment, student, course, status):
    return {"eventId": str(uuid.uuid4()), "schemaVersion": 1, "eventType": kind,
            "occurredAt": datetime.now(timezone.utc).isoformat(), "enrollmentId": enrollment,
            "userId": student, "courseId": course, "status": status}


def publish(topic, payload):
    data = payload if isinstance(payload, str) else json.dumps(payload)
    command(DC + ["exec", "-T", "kafka", "/opt/kafka/bin/kafka-console-producer.sh",
                  "--bootstrap-server", "kafka:29092", "--topic", topic], data + "\n")


def offset(topic):
    text = command(DC + ["exec", "-T", "kafka", "/opt/kafka/bin/kafka-get-offsets.sh",
        "--bootstrap-server", "kafka:29092", "--topic", topic, "--time", "-1"]).stdout.strip()
    return int(text.rsplit(":", 1)[1])


def dlt_contains(topic, start, ids, seconds=90):
    def read():
        p = command(DC + ["exec", "-T", "kafka", "/opt/kafka/bin/kafka-console-consumer.sh",
            "--bootstrap-server", "kafka:29092", "--topic", topic, "--partition", "0",
            "--offset", str(start), "--timeout-ms", "2000", "--property", "print.headers=true"],
            check=False, timeout=15)
        if all(i in p.stdout for i in ids):
            with (OUT / "dlt-records.txt").open("a", encoding="utf-8") as log:
                log.write(p.stdout)
            return True
        return False
    wait(read, seconds)


def ready(service):
    return api(service, "/actuator/health/readiness")[0] == 200


try:
    assert not os.environ.get("COMPOSE_FILE"), "Verify default deployment without an override"
    assert len(set(PORTS.values())) == 4, "Application host ports must be unique"
    for service in PORTS:
        wait(lambda: ready(service))
    check("Default Compose services and consumer assignments ready", ports=PORTS)

    suffix = uuid.uuid4().hex
    email = f"teacher-{suffix}@example.test"
    password = "IntegrationPassword123!"
    teacher = api("academic", "/auth/register", "POST", {"name": "Integration Teacher", "email": email, "password": password})[1]
    sql("academic", f"UPDATE users SET user_type='TEACHER' WHERE id={teacher['userId']}")
    token = api("academic", "/auth/login", "POST", {"email": email, "password": password})[1]["accessToken"]
    student = api("academic", "/auth/register", "POST", {"name": "Integration Student", "email": f"student-{suffix}@example.test", "password": password})[1]["userId"]
    course = api("academic", "/course", "POST", {"name": "EDA integration", "description": suffix}, token)[1]["id"]

    def enroll(wait_for_plan=True):
        code, obj = api("academic", "/enrollment", "POST", {"user_id": student, "course_id": course}, token)
        assert code == 200, (code, obj)
        id = obj["id"]
        if wait_for_plan:
            wait(lambda: sql("learning", f"SELECT count(*) FROM learning_plans WHERE enrollment_id={id}") == "1")
            wait(lambda: sql("certificate", f"SELECT count(*) FROM enrollment_registry WHERE enrollment_id={id}") == "1")
        return id

    def transition(id, status):
        return api("academic", f"/enrollment/{id}/status?status={status}", "PATCH", token=token)

    def plan(id):
        return sql("learning", f"SELECT status FROM learning_plans WHERE enrollment_id={id}")

    def cert_count(id):
        return sql("certificate", f"SELECT count(*) FROM certificates WHERE enrollment_id={id}")

    # Real concurrent HTTP requests, while an operator lock widens the original race window.
    for iteration in range(3):
        id = enroll()
        assert transition(id, "STUDYING")[0] == 200
        wait(lambda: plan(id) == "STUDYING")
        query = f"BEGIN; SELECT id FROM enrollments WHERE id={id} FOR UPDATE; SELECT pg_sleep(6) /* FIX_LOCK_{id} */; COMMIT;"
        lock = subprocess.Popen(DC + ["exec", "-T", "academic-db", "psql", "-U", "academic", "-d", "academic", "-At", "-c", query],
                                cwd=REPO, text=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        wait(lambda: int(sql("academic", f"SELECT count(*) FROM pg_stat_activity WHERE query LIKE '%FIX_LOCK_{id}%' AND wait_event='PgSleep'")) > 0)
        with ThreadPoolExecutor(2) as pool:
            jobs = [pool.submit(transition, id, target) for target in ["COMPLETED", "FAILED"]]
            replies = [job.result(timeout=40) for job in jobs]
        lock.communicate(timeout=10)
        assert sorted(code for code, body in replies) == [200, 409], replies
        state = sql("academic", f"SELECT status FROM enrollments WHERE id={id}")
        wait(lambda: plan(id) == state)
        expected = "1" if state == "COMPLETED" else "0"
        wait(lambda: sql("certificate", f"SELECT status FROM enrollment_registry WHERE enrollment_id={id}") == state)
        if expected == "1":
            wait(lambda: cert_count(id) == "1")
        assert cert_count(id) == expected
        assert sql("academic", f"SELECT count(*) FROM outbox WHERE event_key='{id}'") == "3"
        check("Concurrent terminal requests: one winner, consistent databases", iteration=iteration,
              enrollment=id, http=[code for code, body in replies], academic=state, learning=plan(id), certificates=expected)

    # Required negative schema and identity cases use a known STUDYING enrollment.
    id = enroll()
    code, body = transition(id, "COMPLETED")
    assert code == 409 and "error" in body, (code, body)
    assert sql("academic", f"SELECT count(*) FROM outbox WHERE event_key='{id}'") == "1"
    assert transition(id, "STUDYING")[0] == 200
    wait(lambda: plan(id) == "STUDYING")
    base = event("LearningCompleted", id, student, course, "COMPLETED")
    cases = []
    for field in ["userId", "courseId"]:
        payload = {**base, "eventId": str(uuid.uuid4())}
        del payload[field]
        cases.append(("missing_" + field, payload))
    cases += [("wrong_student", {**base, "eventId": str(uuid.uuid4()), "userId": student + 100000}),
              ("wrong_course", {**base, "eventId": str(uuid.uuid4()), "courseId": course + 100000}),
              ("invalid_status", {**base, "eventId": str(uuid.uuid4()), "status": "FAILED"}),
              ("invalid_schema", {**base, "eventId": str(uuid.uuid4()), "schemaVersion": 99}),
              ("fractional_student", {**base, "eventId": str(uuid.uuid4()), "userId": student + 0.5}),
              ("string_student", {**base, "eventId": str(uuid.uuid4()), "userId": str(student)})]
    start = offset("university.learning.v1.DLT")
    for name, payload in cases:
        publish("university.learning.v1", payload)
    marker = str(uuid.uuid4())
    publish("university.learning.v1", '{"eventId":"' + marker + '",broken')
    dlt_contains("university.learning.v1.DLT", start, [p["eventId"] for name, p in cases] + [marker])
    assert cert_count(id) == "0"
    check("Missing IDs, malformed JSON, wrong identity, invalid schema/status never issue a certificate",
          enrollment=id, cases=[name for name, p in cases] + ["malformed_json"], certificates=0)

    start = offset("university.enrollment.v1.DLT")
    forged = event("EnrollmentStatusChanged", id, student + 100000, course + 100000, "COMPLETED")
    publish("university.enrollment.v1", forged)
    dlt_contains("university.enrollment.v1.DLT", start,
                 [forged["eventId"], "learning-service-v1", "certificate-enrollment-registry-v1"])
    # Both stateful listeners must reject the record, not just one of them.
    for service in ["learning", "certificate"]:
        wait(lambda: sql(service, f"SELECT count(*) FROM inbox WHERE event_id='{forged['eventId']}'") == "0")
    assert plan(id) == "STUDYING" and cert_count(id) == "0"
    check("Corrupted enrollment identity rejected without derived completion", enrollment=id)

    # A valid-shaped completion cannot award a certificate while Academic is still STUDYING.
    early = event("LearningCompleted", id, student, course, "COMPLETED")
    start = offset("university.learning.v1.DLT")
    publish("university.learning.v1", early)
    dlt_contains("university.learning.v1.DLT", start, [early["eventId"]], seconds=100)
    assert cert_count(id) == "0"
    check("Completion without authoritative completed enrollment is dead-lettered", enrollment=id)

    # Stop an actual consumer, complete the enrollment, then prove catch-up and replay idempotence.
    command(DC + ["stop", "certificate-service"])
    try:
        assert transition(id, "COMPLETED")[0] == 200
        wait(lambda: plan(id) == "COMPLETED")
        assert cert_count(id) == "0"
    finally:
        command(DC + ["start", "certificate-service"])
    wait(lambda: cert_count(id) == "1")
    expected_identity = f"{student}|{course}"
    assert sql("certificate", f"SELECT user_id,course_id FROM certificates WHERE enrollment_id={id}") == expected_identity
    completion = json.loads(sql("learning", f"SELECT payload FROM outbox WHERE event_key='{id}' ORDER BY sequence_id LIMIT 1"))
    publish("university.learning.v1", completion)
    barrier = {**completion, "eventId": str(uuid.uuid4())}
    publish("university.learning.v1", barrier)
    wait(lambda: sql("certificate", f"SELECT count(*) FROM inbox WHERE event_id='{barrier['eventId']}'") == "1")
    assert cert_count(id) == "1"
    check("Valid completion, stopped consumer recovery and duplicates", enrollment=id, certificate_identity=expected_identity, certificates=1)

    # Database outage: retries preserve valid records rather than moving infrastructure failures to DLT.
    start = offset("university.enrollment.v1.DLT")
    command(DC + ["stop", "learning-db"])
    try:
        id = enroll(wait_for_plan=False)
        wait(lambda: api("learning", "/actuator/health/readiness")[0] == 503)
        time.sleep(7)
        assert offset("university.enrollment.v1.DLT") == start
    finally:
        command(DC + ["start", "learning-db"])
    wait(lambda: plan(id) == "ENROLLED", seconds=180)
    wait(lambda: ready("learning"))
    check("Consumer database outage recovers without dead-lettering valid enrollment", enrollment=id)

    # Broker outage: HTTP commits independently; readiness reports the broker failure.
    command(DC + ["stop", "kafka"])
    try:
        began = time.monotonic()
        id = enroll(wait_for_plan=False)
        elapsed = round(time.monotonic() - began, 3)
        assert sql("academic", f"SELECT count(*) FROM outbox WHERE event_key='{id}' AND published_at IS NULL") == "1"
        assert sql("learning", f"SELECT count(*) FROM learning_plans WHERE enrollment_id={id}") == "0"
        wait(lambda: api("academic", "/actuator/health/readiness")[0] == 503)
    finally:
        command(DC + ["start", "kafka"])
    wait(lambda: plan(id) == "ENROLLED", seconds=180)
    wait(lambda: sql("academic", f"SELECT count(*) FROM outbox WHERE event_key='{id}' AND published_at IS NULL") == "0")
    for service in PORTS:
        wait(lambda: ready(service), seconds=180)
    check("Broker outage preserves pending outbox and catches up", enrollment=id, http_seconds=elapsed)

    for topic in ["university.enrollment.v1", "university.learning.v1"]:
        p = command(DC + ["exec", "-T", "kafka", "/opt/kafka/bin/kafka-console-consumer.sh",
            "--bootstrap-server", "kafka:29092", "--topic", topic, "--from-beginning", "--timeout-ms", "3000",
            "--property", "print.key=true"], check=False, timeout=20)
        (OUT / (topic + ".txt")).write_text(p.stdout, encoding="utf-8")
    (OUT / "kafka-groups.txt").write_text(command(DC + ["exec", "-T", "kafka", "/opt/kafka/bin/kafka-consumer-groups.sh",
        "--bootstrap-server", "kafka:29092", "--all-groups", "--describe"]).stdout, encoding="utf-8")
    (OUT / "docker-ps.json").write_text(command(DC + ["ps", "--format", "json"]).stdout, encoding="utf-8")
    RESULTS["result"] = "PASS"
    print("REAL DOCKER/KAFKA INTEGRATION PASSED", flush=True)
except BaseException as error:
    RESULTS["result"] = "FAIL"
    RESULTS["error"] = repr(error)
    raise
finally:
    (OUT / "integration-results.json").write_text(json.dumps(RESULTS, indent=2), encoding="utf-8")
