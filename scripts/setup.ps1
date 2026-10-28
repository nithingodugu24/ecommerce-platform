$ErrorActionPreference = 'Stop'
$envFile = Join-Path (Split-Path $PSScriptRoot) '.env'
function New-LocalSecret { [Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32)) }
if (-not (Test-Path -LiteralPath $envFile)) {
  @("POSTGRES_USER=ecommerce", "POSTGRES_PASSWORD=$(New-LocalSecret)", "JWT_SECRET=$(New-LocalSecret)", "INTERNAL_SERVICE_KEY=$(New-LocalSecret)", "APP_SITE_URL=http://localhost:3000") | Set-Content -LiteralPath $envFile
} elseif (-not (Select-String -LiteralPath $envFile -Pattern '^INTERNAL_SERVICE_KEY=' -Quiet)) {
  Add-Content -LiteralPath $envFile -Value "`nINTERNAL_SERVICE_KEY=$(New-LocalSecret)"
}
Write-Output 'Local environment is ready. Add Stripe test keys to .env when needed.'

if (-not (Select-String -LiteralPath $envFile -Pattern '^GRAFANA_ADMIN_PASSWORD=' -Quiet)) { Add-Content -LiteralPath $envFile -Value "GRAFANA_ADMIN_PASSWORD=$(New-LocalSecret)" }
$metricsFolder = Join-Path (Split-Path $PSScriptRoot) '.local'
New-Item -ItemType Directory -Path $metricsFolder -Force | Out-Null
$keyLine = (Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^INTERNAL_SERVICE_KEY=' } | Select-Object -First 1)
[System.IO.File]::WriteAllText((Join-Path $metricsFolder 'metrics.key'), $keyLine.Substring('INTERNAL_SERVICE_KEY='.Length))
if (-not (Select-String -LiteralPath $envFile -Pattern '^DEMO_ADMIN_PASSWORD=' -Quiet)) { Add-Content -LiteralPath $envFile -Value "DEMO_ADMIN_PASSWORD=$(New-LocalSecret)" }
