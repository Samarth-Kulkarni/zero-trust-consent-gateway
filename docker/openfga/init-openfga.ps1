# PowerShell script to initialize OpenFGA store, model, and tuples
param (
    [string]$OpenFgaUrl = "http://localhost:8082",
    [string]$StoreName = "consent-gateway"
)

$ErrorActionPreference = "Stop"

Write-Host "Connecting to OpenFGA at $OpenFgaUrl..." -ForegroundColor Cyan

# 1. Check or Create Store
$storesResponse = Invoke-RestMethod -Uri "$OpenFgaUrl/stores" -Method Get -ContentType "application/json"
$existingStore = $storesResponse.stores | Where-Object { $_.name -eq $StoreName } | Select-Object -First 1

if ($null -ne $existingStore) {
    $storeId = $existingStore.id
    Write-Host "Found existing store '$StoreName' with ID: $storeId" -ForegroundColor Yellow
} else {
    $createStoreBody = @{ name = $StoreName } | ConvertTo-Json
    $newStore = Invoke-RestMethod -Uri "$OpenFgaUrl/stores" -Method Post -Body $createStoreBody -ContentType "application/json"
    $storeId = $newStore.id
    Write-Host "Created new store '$StoreName' with ID: $storeId" -ForegroundColor Green
}

# 2. Upload Authorization Model
$modelPath = Join-Path $PSScriptRoot "model.json"
$modelContent = Get-Content -Raw -Path $modelPath

Write-Host "Uploading authorization model..." -ForegroundColor Cyan
$modelResponse = Invoke-RestMethod -Uri "$OpenFgaUrl/stores/$storeId/authorization-models" -Method Post -Body $modelContent -ContentType "application/json"
$modelId = $modelResponse.authorization_model_id
Write-Host "Created authorization model ID: $modelId" -ForegroundColor Green

# 3. Write Sample Relationship Tuples
$tuplesPayload = @{
    writes = @{
        tuple_keys = @(
            @{
                user = "user:alice"
                relation = "can_access"
                object = "financial_resource:account_123"
            },
            @{
                user = "app:budgetly"
                relation = "can_access"
                object = "financial_resource:account_123"
            }
        )
    }
} | ConvertTo-Json -Depth 5

Write-Host "Writing sample relationship tuples..." -ForegroundColor Cyan
try {
    Invoke-RestMethod -Uri "$OpenFgaUrl/stores/$storeId/write" -Method Post -Body $tuplesPayload -ContentType "application/json"
    Write-Host "Sample tuples written successfully!" -ForegroundColor Green
} catch {
    if ($_.Exception.Message -match "already exists" -or $_.ErrorDetails.Message -match "already exists") {
        Write-Host "Sample tuples already exist in store. Skipping write." -ForegroundColor Yellow
    } else {
        Write-Warning "Could not write tuples: $($_.Exception.Message)"
    }
}

# 4. Save configuration for Spring Boot
$configFile = Join-Path $PSScriptRoot "openfga-ids.env"
@"
OPENFGA_STORE_ID=$storeId
OPENFGA_MODEL_ID=$modelId
"@ | Out-File -FilePath $configFile -Encoding utf8

Write-Host "`nOpenFGA initialized successfully!" -ForegroundColor Green
Write-Host "Store ID: $storeId"
Write-Host "Model ID: $modelId"
Write-Host "Config saved to $configFile"
