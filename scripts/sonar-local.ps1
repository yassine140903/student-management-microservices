# Local SonarQube analysis (fallback when SonarCloud is not available).
#
# Prerequisites:
#   1. cd backend; docker compose --profile sonar up -d sonarqube
#   2. Open http://localhost:9000 (admin / admin the first time), create a project token:
#      My Account > Security > Generate token (type "Global analysis" or "Project analysis").
#   3. $env:SONAR_TOKEN = '<the token>'   (not saved anywhere)
#   4. $env:JAVA_HOME   = 'C:\Program Files\Android\Android Studio\jbr'
#
# Then, from the repository root:   .\scripts\sonar-local.ps1
# Result: http://localhost:9000/dashboard?id=yassine140903_student-management-microservices

$ErrorActionPreference = 'Stop'
if (-not $env:SONAR_TOKEN) { throw 'Set $env:SONAR_TOKEN to a token created in the local SonarQube first.' }
$root = Split-Path -Parent $PSScriptRoot

Write-Host '1/2 Build, tests and JaCoCo coverage of the six services...'
Push-Location (Join-Path $root 'backend')
try {
    & .\mvnw.cmd -B org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent verify org.jacoco:jacoco-maven-plugin:0.8.13:report
    if ($LASTEXITCODE -ne 0) { throw "Maven build failed ($LASTEXITCODE)" }
} finally { Pop-Location }

Write-Host '2/2 SonarScanner (Docker) -> http://localhost:9000 ...'
docker run --rm `
    -e SONAR_HOST_URL=http://host.docker.internal:9000 `
    -e SONAR_TOKEN=$env:SONAR_TOKEN `
    -v "${root}:/usr/src" `
    sonarsource/sonar-scanner-cli
if ($LASTEXITCODE -ne 0) { throw "Sonar analysis failed ($LASTEXITCODE)" }
Write-Host 'Done: http://localhost:9000/dashboard?id=yassine140903_student-management-microservices'
