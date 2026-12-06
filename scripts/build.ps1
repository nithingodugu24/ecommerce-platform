$ErrorActionPreference = 'Stop'

mvn -B -ntp verify @args

Push-Location (Join-Path (Split-Path $PSScriptRoot) 'frontend')
try {
    npm ci
    npm run lint
    npm test
    npm run build
} finally {
    Pop-Location
}
