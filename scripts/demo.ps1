param([int]$TimeoutSeconds = 240)
$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot)

. "$PSScriptRoot/settings.ps1"
$ports = Get-ServicePorts

function Assert-That($Condition, $Message) {
    if (-not $Condition) { throw $Message }
    Write-Host "PASS: $Message" -ForegroundColor Green
}
function Wait-Until([scriptblock]$Check, [string]$Message) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    do {
        try { if (& $Check) { Write-Host "PASS: $Message"; return } } catch { }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    throw "Timed out: $Message"
}
function Api($Port, $Path, $Method = 'Get', $Body = $null, $Token = $null) {
    $options = @{ Uri = "http://localhost:$Port$Path"; Method = $Method; TimeoutSec = 10 }
    if ($null -ne $Body) { $options.Body = ConvertTo-Json $Body; $options.ContentType = 'application/json' }
    if ($Token) { $options.Headers = @{Authorization="Bearer $Token"} }
    $response = Invoke-RestMethod @options
    return $response
}
function Sql($Service, $Query) {
    $result = & docker compose exec -T "$Service-db" psql -U $Service -d $Service -At -c $Query
    if ($LASTEXITCODE -ne 0) { throw "SQL failed in $Service" }
    return ($result -join "`n").Trim()
}
try {
    foreach ($port in $ports.academic,$ports.learning,$ports.certificate,$ports.notification) {
        Wait-Until { (Api $port '/actuator/health/readiness').status -eq 'UP' } "Service on $port is ready"
    }
    $suffix = [Guid]::NewGuid().ToString('N')
    $teacherEmail = "teacher-$suffix@example.test"
    $password = 'DefensePassword123!'
    $teacher = Api $ports.academic '/auth/register' Post @{name='Defense Teacher';email=$teacherEmail;password=$password}
    # Explicit local demonstration bootstrap; the public API cannot grant teacher privileges.
    Sql 'academic' "UPDATE users SET user_type='TEACHER' WHERE id=$($teacher.userId)" | Out-Null
    $login = Api $ports.academic '/auth/login' Post @{email=$teacherEmail;password=$password}
    $token = $login.accessToken
    $student = Api $ports.academic '/auth/register' Post @{name='Defense Student';email="student-$suffix@example.test";password=$password}
    $course = Api $ports.academic '/course' Post @{name="Kafka EDA $suffix";description='Asynchronous Digital University course'} $token
    $enrollment = Api $ports.academic '/enrollment' Post @{user_id=$student.userId;course_id=$course.id} $token
    $id = [long]$enrollment.id
    Write-Host "Demonstrating enrollment $id, student $($student.userId), course $($course.id)"
    Wait-Until { @(Api $ports.learning "/learning-plans?enrollmentId=$id").Count -eq 1 } 'EnrollmentCreated creates a learning plan asynchronously'
    Wait-Until { @(Api $ports.notification "/notifications?enrollmentId=$id").Count -eq 1 } 'Notification service independently consumes EnrollmentCreated'
    Assert-That (@(Api $ports.certificate "/certificates?enrollmentId=$id").Count -eq 0) 'Enrollment alone does not earn a certificate'

    docker compose stop certificate-service
    if ($LASTEXITCODE -ne 0) { throw 'Could not stop certificate-service' }
    Api $ports.academic "/enrollment/$id/status?status=STUDYING" Patch $null $token | Out-Null
    Api $ports.academic "/enrollment/$id/status?status=COMPLETED" Patch $null $token | Out-Null
    Wait-Until { (Api $ports.learning "/learning-plans?enrollmentId=$id")[0].status -eq 'COMPLETED' } 'Learning service projects status changes and publishes LearningCompleted'
    Wait-Until { @(Api $ports.notification "/notifications?enrollmentId=$id").Count -eq 4 } 'Four independent in-app notifications persisted'
    Assert-That ((Sql 'certificate' "SELECT count(*) FROM certificates WHERE enrollment_id=$id") -eq '0') 'Certificate consumer is offline while other services make progress'
    docker compose start certificate-service
    if ($LASTEXITCODE -ne 0) { throw 'Could not restart certificate-service' }
    Wait-Until { @(Api $ports.certificate "/certificates?enrollmentId=$id").Count -eq 1 } 'Restarted certificate consumer catches up from Kafka'

    $payload = Sql 'learning' "SELECT payload FROM outbox WHERE event_key='$id' ORDER BY sequence_id LIMIT 1"
    Assert-That (-not [string]::IsNullOrWhiteSpace($payload)) 'LearningCompleted is present in the learning database outbox'
    $payload | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:29092 --topic university.learning.v1
    if ($LASTEXITCODE -ne 0) { throw 'Could not replay event' }
    # A new valid event after the replay serves as a partition-ordered processing barrier.
    $barrier = $payload | ConvertFrom-Json
    $barrier.eventId = [Guid]::NewGuid().ToString()
    $barrierJson = $barrier | ConvertTo-Json -Compress
    $barrierJson | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:29092 --topic university.learning.v1
    if ($LASTEXITCODE -ne 0) { throw 'Could not publish processing barrier' }
    Wait-Until { (Sql 'certificate' "SELECT count(*) FROM inbox WHERE event_id='$($barrier.eventId)'") -eq '1' } 'Certificate consumer processed replay and subsequent event'
    Wait-Until { (Sql 'notification' "SELECT count(*) FROM inbox WHERE event_id='$($barrier.eventId)'") -eq '1' } 'Notification consumer processed replay and subsequent event'
    Assert-That ((Sql 'certificate' "SELECT count(*) FROM certificates WHERE enrollment_id=$id") -eq '1') 'Replayed and semantically repeated completion events do not duplicate certificates'
    Assert-That ((Sql 'notification' "SELECT count(*) FROM notifications WHERE enrollment_id=$id") -eq '5') 'Duplicate event ID is ignored; a distinct event produces one notification'

    foreach ($service in 'academic','learning','certificate','notification') {
        Write-Host "`nDATABASE: $service"
        $query = switch ($service) {
            academic { "SELECT id,user_id,course_id,status FROM enrollments WHERE id=$id" }
            learning { "SELECT * FROM learning_plans WHERE enrollment_id=$id" }
            certificate { "SELECT * FROM certificates WHERE enrollment_id=$id" }
            notification { "SELECT * FROM notifications WHERE enrollment_id=$id ORDER BY id" }
        }
        docker compose exec -T "$service-db" psql -U $service -d $service -c $query
        if ($LASTEXITCODE -ne 0) { throw "Inspection failed: $service" }
    }
    Write-Host "`nDEMONSTRATION PASSED (enrollment $id)" -ForegroundColor Green
} finally {
    # Restore the consumer if any assertion failed during the outage demonstration.
    docker compose start certificate-service | Out-Null
    Pop-Location
}
