param([int]$TimeoutSeconds = 240)
$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot)
try {
    . "$PSScriptRoot/settings.ps1"
    $ports = Get-ServicePorts
    $config = docker compose config --format json | ConvertFrom-Json
    foreach ($port in $ports.Values) {
        $client = [Net.Sockets.TcpClient]::new()
        try {
            $connected = $client.ConnectAsync('127.0.0.1', $port).Wait(300) -and $client.Connected
            if ($connected) {
                $owned = docker ps --filter "publish=$port" --filter "label=com.docker.compose.project=$($config.name)" --format '{{.ID}}'
                if (-not $owned) { throw "Host port $port is occupied. Set a free port in .env before starting." }
            }
        } catch [System.AggregateException] { } finally { $client.Dispose() }
    }
    docker compose up -d --build --wait --wait-timeout $TimeoutSeconds
    if ($LASTEXITCODE -ne 0) { throw 'Compose did not reach readiness; inspect docker compose ps and logs' }
    Write-Host 'All services are ready. Run ./scripts/demo.ps1.'
} finally { Pop-Location }
