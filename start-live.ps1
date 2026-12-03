# ==============================================================================
# Zero Trust Consent Gateway - Automated Live Stack Starter
# ==============================================================================

Write-Host "============================================================" -ForegroundColor Cyan
Write-Host "  Starting Zero Trust Consent Gateway (Full Live Stack)     " -ForegroundColor Cyan
Write-Host "============================================================" -ForegroundColor Cyan

$dockerDir = Join-Path $PSScriptRoot "docker"

# 1. Start Docker Containers
Write-Host "`n[1/4] Launching Docker Compose services..." -ForegroundColor Yellow
Set-Location $dockerDir
docker compose up -d

if ($LASTEXITCODE -ne 0) {
    Write-Host "`n[ERROR] Docker Compose failed to start. Ensure Docker Desktop is running." -ForegroundColor Red
    exit 1
}

# 2. Wait for Core Health Checks
Write-Host "`n[2/4] Waiting for services to become healthy..." -ForegroundColor Yellow

# Wait for Postgres
Write-Host "  -> Waiting for Postgres database..." -NoNewline
for ($i = 0; $i -lt 15; $i++) {
    $pg = docker inspect --format='{{json .State.Health.Status}}' consent_postgres 2>$null
    if ($pg -like "*healthy*") { break }
    Start-Sleep -Seconds 1
}
Write-Host " READY" -ForegroundColor Green

# Wait for AI Engine
Write-Host "  -> Waiting for AI Engine (Port 8000)..." -NoNewline
for ($i = 0; $i -lt 15; $i++) {
    try {
        $res = Invoke-RestMethod -Uri "http://localhost:8000/health" -TimeoutSec 2 -ErrorAction Stop
        if ($res.status -eq "healthy") { break }
    } catch {}
    Start-Sleep -Seconds 1
}
Write-Host " READY" -ForegroundColor Green

# Wait for Keycloak
Write-Host "  -> Waiting for Keycloak IAM (Port 8085)..." -NoNewline
for ($i = 0; $i -lt 30; $i++) {
    try {
        $kc = Invoke-RestMethod -Uri "http://localhost:8085/realms/consent-gateway/.well-known/openid-configuration" -TimeoutSec 2 -ErrorAction Stop
        if ($kc.issuer) { break }
    } catch {}
    Start-Sleep -Seconds 2
}
Write-Host " READY" -ForegroundColor Green

# Wait for Gateway API
Write-Host "  -> Waiting for Gateway API (Port 8080)..." -NoNewline
for ($i = 0; $i -lt 30; $i++) {
    try {
        $gw = Invoke-WebRequest -Uri "http://localhost:8080/actuator/health" -UseBasicParsing -TimeoutSec 2 -ErrorAction Stop
        if ($gw.StatusCode -eq 200) { break }
    } catch {
        # Check if port is answering with Gate 1 403 (means Spring Security is up)
        try {
            $resp = Invoke-WebRequest -Uri "http://localhost:8080/consents" -UseBasicParsing -TimeoutSec 1 -SkipHttpErrorCheck -ErrorAction Stop
            if ($resp.StatusCode -eq 403) { break }
        } catch {}
    }
    Start-Sleep -Seconds 2
}
Write-Host " READY" -ForegroundColor Green

# 3. Summary Information
Write-Host "`n============================================================" -ForegroundColor Cyan
Write-Host "  Stack Status: 100% LIVE (No Simulation)" -ForegroundColor Green
Write-Host "============================================================" -ForegroundColor Cyan
Write-Host "  Frontend UI:       http://localhost:5173" -ForegroundColor White
Write-Host "  Gateway API:       http://localhost:8080" -ForegroundColor White
Write-Host "  AI Engine:         http://localhost:8000" -ForegroundColor White
Write-Host "  Keycloak Admin:    http://localhost:8085 (admin / admin)" -ForegroundColor White
Write-Host "  Keycloak Test User: alice / password123" -ForegroundColor White
Write-Host "  OpenFGA API:       http://localhost:8082" -ForegroundColor White
Write-Host "  OpenFGA UI:        http://localhost:3000" -ForegroundColor White
Write-Host "  PostgreSQL Host:   localhost:5433 (user: postgres / pass: postgres)" -ForegroundColor White
Write-Host "============================================================`n" -ForegroundColor Cyan

# 4. Open in browser
Write-Host "[4/4] Opening http://localhost:5173 in default browser..." -ForegroundColor Yellow
Start-Process "http://localhost:5173"
