<#
.SYNOPSIS
    Starts the core infrastructure (Docker) and the Spring services in dependency order.
.DESCRIPTION
    1. docker compose --profile core up -d   (MySQL + Axon Server), waits until healthy
    2. starts each built service jar on the host JVM with capped memory, waits for /actuator/health = UP
       order: config-server -> discovery-server -> api-gateway -> student -> course -> enrollment
    Services whose module has no runnable jar yet (before their milestone) are skipped with a warning.
    Logs go to logs\<service>.log, PIDs to .run\<service>.pid (both git-ignored).
    config-server reads config-repo/ from disk (native profile) unless -ConfigSource git is given; the git
    backend honours the CONFIG_GIT_URI and CONFIG_GIT_LABEL environment variables (see README).
.EXAMPLE
    .\scripts\start-all.ps1
.EXAMPLE
    .\scripts\start-all.ps1 -Obs                       # also start Zipkin, Prometheus, Grafana
.EXAMPLE
    .\scripts\start-all.ps1 -Only config-server,discovery-server -SkipDocker
.EXAMPLE
    $env:CONFIG_GIT_LABEL = 'm1-platform'; .\scripts\start-all.ps1 -SkipDocker -Only config-server -ConfigSource git
#>
[CmdletBinding()]
param(
    [switch]$SkipDocker,
    [switch]$Obs,
    [string[]]$Only,
    [ValidateSet('git', 'native')]
    [string]$ConfigSource = 'native',
    [int]$TimeoutSeconds = 120
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"

Import-DotEnv
New-Item -ItemType Directory -Force -Path $LogDir, $RunDir | Out-Null

if (-not $SkipDocker) {
    Write-Host '== Docker infrastructure' -ForegroundColor Cyan
    $profiles = @('--profile', 'core')
    if ($Obs) { $profiles += @('--profile', 'obs') }
    Invoke-Docker compose --project-directory $RepoRoot @profiles up -d | ForEach-Object { Write-Host "  $_" }
    if ($LASTEXITCODE -ne 0) { throw 'docker compose up failed (is Docker Desktop running?).' }

    Wait-Until { (Get-ContainerHealth 'sms-mysql') -eq 'healthy' } 'MySQL (sms-mysql)' $TimeoutSeconds
    Wait-Until { Test-HttpHealthy 'http://localhost:8024/actuator/health' } 'Axon Server (:8024)' $TimeoutSeconds
}

$java = Get-JavaExe
$selected = $Services
if ($Only) { $selected = $Services | Where-Object { $Only -contains $_.Name } }

Write-Host '== Spring services' -ForegroundColor Cyan
foreach ($svc in $selected) {
    $name = $svc.Name
    $healthUrl = "http://localhost:$($svc.Port)/actuator/health"

    if (Get-RunningServiceProcess $name) {
        Write-Host "  $name already running (pid file in .run\)" -ForegroundColor Yellow
        continue
    }

    $jar = Get-ServiceJar $name
    if (-not $jar -or -not (Test-JarIsExecutable $jar)) {
        Write-Warning "$name has no runnable jar yet (build it with .\mvnw.cmd package) - skipped."
        continue
    }

    $jvmOpts = $JvmOptsBusiness
    if ($svc.Kind -eq 'infra') { $jvmOpts = $JvmOptsInfra }

    # Only config-server has a choice of backend: native = config-repo/ on disk, git = clone of CONFIG_GIT_URI.
    $extraArgs = @()
    if ($name -eq 'config-server') { $extraArgs = @("-Dspring.profiles.active=$ConfigSource") }

    $log = Join-Path $LogDir "$name.log"
    $errLog = Join-Path $LogDir "$name.err.log"
    $arguments = $jvmOpts + $extraArgs + @('-jar', "`"$jar`"")

    Write-Host "  starting $name ($($jvmOpts[0]))$(if ($name -eq 'config-server') { ", config source: $ConfigSource" })"
    $proc = Start-Process -FilePath $java -ArgumentList $arguments -WorkingDirectory $RepoRoot `
        -RedirectStandardOutput $log -RedirectStandardError $errLog -WindowStyle Hidden -PassThru
    Set-Content -Path (Get-PidFile $name) -Value $proc.Id -Encoding ascii

    Wait-Until { Test-HttpHealthy $healthUrl } "$name ($healthUrl)" $TimeoutSeconds
}

Write-Host '== Done' -ForegroundColor Cyan
