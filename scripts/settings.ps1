function Get-ServicePorts {
    $json = docker compose config --format json
    if ($LASTEXITCODE -ne 0) { throw 'Invalid Compose configuration' }
    $configuration = $json | ConvertFrom-Json
    $ports = @{}
    foreach ($service in 'academic','learning','certificate','notification','kafka') {
        $name = if ($service -eq 'kafka') { 'kafka' } else { "$service-service" }
        $ports[$service] = [int]$configuration.services.$name.ports[0].published
    }
    if (@($ports.Values | Select-Object -Unique).Count -ne 5) { throw 'Host ports must be unique' }
    return $ports
}
