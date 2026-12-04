# Local SonarQube analysis in Docker: the fallback when SonarCloud or the Wi-Fi is not available.
# Once the images are pulled and the token exists, nothing here needs the internet.
#
# One time, with internet (see docs/COMMANDS.md, "Quality"):
#   1. cd backend; docker compose --profile sonar up -d sonarqube; docker pull sonarsource/sonar-scanner-cli
#   2. Open http://localhost:9000, log in (admin / admin, then choose a new password),
#      My Account > Security > Generate token (type "Global analysis").
#   3. Put the token in backend/.env (git-ignored):   SONAR_TOKEN=squ_...
#
# Then, from the repository root (SonarQube running, JAVA_HOME set):
#   .\scripts\sonar-local.ps1              # build + tests + coverage (backend and frontend), then analysis
#   .\scripts\sonar-local.ps1 -SkipBuild   # analysis only, reuses the last build (faster)
#   .\scripts\sonar-local.ps1 -Offline     # Maven in offline mode (uses ~/.m2 only)
# Result: http://localhost:9000/dashboard?id=yassine140903_student-management-microservices

param(
    [switch]$SkipBuild,
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$dashboard = 'http://localhost:9000/dashboard?id=yassine140903_student-management-microservices'

# Token: environment variable first, otherwise backend/.env (never printed).
if (-not $env:SONAR_TOKEN) {
    $envFile = Join-Path $root 'backend\.env'
    if (Test-Path $envFile) {
        $line = Get-Content $envFile | Where-Object { $_ -match '^\s*SONAR_TOKEN\s*=\s*\S' } | Select-Object -First 1
        if ($line) { $env:SONAR_TOKEN = ($line -split '=', 2)[1].Trim() }
    }
}
if (-not $env:SONAR_TOKEN) {
    throw 'No token: set SONAR_TOKEN in backend/.env (or $env:SONAR_TOKEN). See the top of this script.'
}

# SonarQube must be up before spending time on the build.
try {
    $status = (Invoke-RestMethod -TimeoutSec 5 http://localhost:9000/api/system/status).status
} catch {
    throw 'SonarQube is not reachable on http://localhost:9000. Start it: cd backend; docker compose --profile sonar up -d sonarqube'
}
if ($status -ne 'UP') { throw "SonarQube is not ready yet (status $status). Wait a minute and run again." }

if (-not $SkipBuild) {
    Write-Host '1/3 Build, tests and JaCoCo coverage of the backend modules...'
    $mvnArgs = @('-B')
    if ($Offline) { $mvnArgs += '-o' }
    $mvnArgs += @('org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent', 'verify', 'org.jacoco:jacoco-maven-plugin:0.8.13:report')
    Push-Location (Join-Path $root 'backend')
    try {
        & .\mvnw.cmd @mvnArgs
        if ($LASTEXITCODE -ne 0) { throw "Maven build failed ($LASTEXITCODE)" }
    } finally { Pop-Location }
    Write-Host '2/3 Frontend tests with coverage (frontend/coverage)...'
    Push-Location (Join-Path $root 'frontend')
    try {
        npm run test:coverage
        if ($LASTEXITCODE -ne 0) { throw "Frontend tests failed ($LASTEXITCODE)" }
    } finally { Pop-Location }
} else {
    Write-Host '1-2/3 Skipped: reusing the last build (backend/*/target, frontend/coverage).'
}

Write-Host '3/3 SonarScanner (Docker) -> http://localhost:9000 ...'
# The whole demo stack + SonarQube already fill most of Docker's memory; an uncapped scanner
# (Java + the Node.js process of the TypeScript analysis) took the Docker engine down once.
$demoRunning = docker ps --filter 'name=backend-api-gateway' --format '{{.Names}}'
if ($demoRunning) {
    Write-Warning 'The demo stack is running: the analysis is safer with it stopped (cd backend; docker compose stop).'
}
# --pull never: use the image already on the PC, never reach Docker Hub.
# --memory: if the scanner needs more, Docker kills the scanner only, not the engine.
docker run --rm --pull never --memory 3g `
    -e SONAR_HOST_URL=http://host.docker.internal:9000 `
    -e SONAR_TOKEN `
    -e 'SONAR_SCANNER_JAVA_OPTS=-Xmx1g' `
    -v "${root}:/usr/src" `
    sonarsource/sonar-scanner-cli `
    '-Dsonar.javascript.node.maxspace=1536'
if ($LASTEXITCODE -ne 0) { throw "Sonar analysis failed ($LASTEXITCODE)" }
Write-Host "Done: $dashboard"
