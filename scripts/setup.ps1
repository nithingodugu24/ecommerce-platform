$ErrorActionPreference = 'Stop'
$rootDir = Split-Path $PSScriptRoot
$envFile = Join-Path $rootDir '.env'

function New-LocalSecret {
    [Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
}

function Set-OrAppendEnvKey {
    param(
        [string]$Path,
        [string]$Key,
        [string]$Value
    )
    $lines = if (Test-Path -LiteralPath $Path) { @(Get-Content -LiteralPath $Path) } else { @() }
    $existingIndex = -1
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match "^$Key=") {
            $existingIndex = $i
            break
        }
    }
    if ($existingIndex -ge 0) {
        $currentVal = $lines[$existingIndex].Substring($Key.Length + 1).Trim()
        if ([string]::IsNullOrWhiteSpace($currentVal) -or $currentVal -like 'replace_with_*' -or $currentVal -like 'your_*') {
            $lines[$existingIndex] = "$Key=$Value"
            Set-Content -LiteralPath $Path -Value $lines
        }
    } else {
        $lines += "$Key=$Value"
        Set-Content -LiteralPath $Path -Value $lines
    }
}

if (-not (Test-Path -LiteralPath $envFile)) {
    @(
        "POSTGRES_USER=ecommerce"
        "POSTGRES_PASSWORD=$(New-LocalSecret)"
        "JWT_SECRET=$(New-LocalSecret)"
        "INTERNAL_SERVICE_KEY=$(New-LocalSecret)"
        "APP_SITE_URL=http://localhost:3000"
        "COOKIE_SECURE=false"
        "DEMO_SEED_ENABLED=false"
        "DEMO_ADMIN_PASSWORD=$(New-LocalSecret)"
        "TRACING_ENABLED=false"
        "GRAFANA_ADMIN_PASSWORD=$(New-LocalSecret)"
    ) | Set-Content -LiteralPath $envFile
} else {
    Set-OrAppendEnvKey -Path $envFile -Key 'POSTGRES_USER' -Value 'ecommerce'
    Set-OrAppendEnvKey -Path $envFile -Key 'POSTGRES_PASSWORD' -Value (New-LocalSecret)
    Set-OrAppendEnvKey -Path $envFile -Key 'JWT_SECRET' -Value (New-LocalSecret)
    Set-OrAppendEnvKey -Path $envFile -Key 'INTERNAL_SERVICE_KEY' -Value (New-LocalSecret)
    Set-OrAppendEnvKey -Path $envFile -Key 'APP_SITE_URL' -Value 'http://localhost:3000'
    Set-OrAppendEnvKey -Path $envFile -Key 'GRAFANA_ADMIN_PASSWORD' -Value (New-LocalSecret)
    Set-OrAppendEnvKey -Path $envFile -Key 'DEMO_ADMIN_PASSWORD' -Value (New-LocalSecret)
}

$metricsFolder = Join-Path $rootDir '.local'
New-Item -ItemType Directory -Path $metricsFolder -Force | Out-Null
$keyLine = (Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^INTERNAL_SERVICE_KEY=' } | Select-Object -First 1)
[System.IO.File]::WriteAllText((Join-Path $metricsFolder 'metrics.key'), $keyLine.Substring('INTERNAL_SERVICE_KEY='.Length).Trim())

Write-Output 'Local environment is ready. Add Stripe test keys to .env when needed.'
