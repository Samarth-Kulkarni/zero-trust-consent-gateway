# ==============================================================================
# Zero Trust Consent Gateway - Automated Stack Teardown
# ==============================================================================

Write-Host "Stopping Zero Trust Consent Gateway Docker services..." -ForegroundColor Yellow
$dockerDir = Join-Path $PSScriptRoot "docker"
Set-Location $dockerDir
docker compose down

Write-Host "`nAll services stopped successfully." -ForegroundColor Green
