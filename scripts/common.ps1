# Shared settings and helpers for the run scripts. Dot-source it:  . "$PSScriptRoot\common.ps1"
# Compatible with Windows PowerShell 5.1 and PowerShell 7. Keep this file ASCII-only.

$RepoRoot = Split-Path -Parent $PSScriptRoot
$LogDir   = Join-Path $RepoRoot 'logs'
$RunDir   = Join-Path $RepoRoot '.run'

# JVM options shared by every Spring service. Change them only deliberately: the memory budget depends on them.
$JvmOptsCommon   = @('-Xms64m', '-XX:MaxMetaspaceSize=160m', '-XX:+UseSerialGC', '-XX:TieredStopAtLevel=1', '-Xss512k')
$JvmOptsInfra    = @('-Xmx192m') + $JvmOptsCommon
$JvmOptsBusiness = @('-Xmx256m') + $JvmOptsCommon

# Start order matters: config first, then discovery, then everything that registers with it.
# The scripts use them only for health checks.
$Services = @(
    [pscustomobject]@{ Name = 'config-server';      Port = 8888; Kind = 'infra' }
    [pscustomobject]@{ Name = 'discovery-server';   Port = 8761; Kind = 'infra' }
    [pscustomobject]@{ Name = 'api-gateway';        Port = 8080; Kind = 'infra' }
    [pscustomobject]@{ Name = 'student-service';    Port = 8081; Kind = 'business' }
    [pscustomobject]@{ Name = 'course-service';     Port = 8082; Kind = 'business' }
    [pscustomobject]@{ Name = 'enrollment-service'; Port = 8083; Kind = 'business' }
)

function Import-DotEnv {
    # Loads KEY=VALUE lines from .env into this process, so child JVMs inherit them.
    $path = Join-Path $RepoRoot '.env'
    if (-not (Test-Path $path)) {
        throw ".env not found. Copy .env.example to .env and set the passwords."
    }
    foreach ($line in Get-Content $path) {
        $trimmed = $line.Trim()
        if ($trimmed -eq '' -or $trimmed.StartsWith('#')) { continue }
        $idx = $trimmed.IndexOf('=')
        if ($idx -lt 1) { continue }
        $key = $trimmed.Substring(0, $idx).Trim()
        $value = $trimmed.Substring($idx + 1).Trim()
        Set-Item -Path "Env:$key" -Value $value
    }
}

function Get-JavaExe {
    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME 'bin\java.exe'
        if (Test-Path $candidate) { return $candidate }
    }
    $cmd = Get-Command java -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "Java not found: set JAVA_HOME or put java on PATH."
}

function Get-ServiceJar([string]$Module) {
    $target = Join-Path $RepoRoot "$Module\target"
    if (-not (Test-Path $target)) { return $null }
    # The Spring Boot repackaged jar; skip the '-plain' and '.original' artifacts.
    $jar = Get-ChildItem -Path $target -Filter "$Module-*.jar" -File |
        Where-Object { $_.Name -notmatch '-plain\.jar$' -and $_.Name -notmatch 'sources|javadoc' } |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if ($jar) { return $jar.FullName }
    return $null
}

function Test-JarIsExecutable([string]$JarPath) {
    # An empty M0 module still produces a jar, but without a Spring Boot Main-Class.
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($JarPath)
    try {
        $entry = $zip.GetEntry('META-INF/MANIFEST.MF')
        if (-not $entry) { return $false }
        $reader = New-Object System.IO.StreamReader($entry.Open())
        try { return ($reader.ReadToEnd() -match 'Start-Class:') } finally { $reader.Dispose() }
    } finally { $zip.Dispose() }
}

function Test-HttpHealthy([string]$Url) {
    try {
        $response = Invoke-RestMethod -Uri $Url -TimeoutSec 3 -ErrorAction Stop
        return ($response.status -eq 'UP')
    } catch {
        return $false
    }
}

function Wait-Until([scriptblock]$Condition, [string]$What, [int]$TimeoutSeconds = 120) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    Write-Host -NoNewline "  waiting for $what "
    while ((Get-Date) -lt $deadline) {
        if (& $Condition) { Write-Host 'OK' -ForegroundColor Green; return }
        Write-Host -NoNewline '.'
        Start-Sleep -Seconds 2
    }
    Write-Host 'TIMEOUT' -ForegroundColor Red
    throw "Timed out after $TimeoutSeconds s waiting for $what."
}

function Invoke-Docker {
    # Docker writes progress to stderr. Under $ErrorActionPreference = 'Stop', Windows PowerShell 5.1 turns
    # redirected native stderr into a terminating error, so run docker with 'Continue' and rely on the
    # exit code ($LASTEXITCODE) instead. Output (stdout + stderr) is returned as strings.
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & docker @args 2>&1 | ForEach-Object { "$_" }
    } finally {
        $ErrorActionPreference = $previous
    }
}

function Get-ContainerHealth([string]$Container) {
    $status = Invoke-Docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' $Container
    if ($LASTEXITCODE -ne 0) { return 'missing' }
    return "$status".Trim()
}

function Get-PidFile([string]$Name) { return (Join-Path $RunDir "$Name.pid") }

function Get-RunningServiceProcess([string]$Name) {
    $pidFile = Get-PidFile $Name
    if (-not (Test-Path $pidFile)) { return $null }
    $procId = [int](Get-Content $pidFile -TotalCount 1)
    $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
    if ($proc -and $proc.ProcessName -eq 'java') { return $proc }
    return $null
}
