$ErrorActionPreference = 'Stop'
mvn -B -ntp verify @args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Push-Location frontend
try { npm ci; if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }; npm run build; exit $LASTEXITCODE } finally { Pop-Location }
