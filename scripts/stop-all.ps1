<#
.SYNOPSIS
    Stops the Spring services started by start-all.ps1 (reverse order), and optionally the Docker stack.
.EXAMPLE
    .\scripts\stop-all.ps1             # stop Java services only; MySQL / Axon Server keep running
.EXAMPLE
    .\scripts\stop-all.ps1 -Docker     # also docker compose down (volumes and data are kept)
.EXAMPLE
    .\scripts\stop-all.ps1 -Only api-gateway   # stop just one service, e.g. to restart it
#>
[CmdletBinding()]
param(
    [switch]$Docker,
    [string[]]$Only
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"

Write-Host '== Spring services' -ForegroundColor Cyan
$reversed = @($Services)
[array]::Reverse($reversed)
if ($Only) { $reversed = @($reversed | Where-Object { $Only -contains $_.Name }) }
foreach ($svc in $reversed) {
    $name = $svc.Name
    $proc = Get-RunningServiceProcess $name
    if ($proc) {
        Write-Host "  stopping $name (pid $($proc.Id))"
        Stop-Process -Id $proc.Id -Force
    }
    $pidFile = Get-PidFile $name
    if (Test-Path $pidFile) { Remove-Item $pidFile -Force }
}

if ($Docker) {
    Write-Host '== Docker infrastructure' -ForegroundColor Cyan
    Invoke-Docker compose --project-directory $RepoRoot --profile core --profile obs down | ForEach-Object { Write-Host "  $_" }
    if ($LASTEXITCODE -ne 0) { throw 'docker compose down failed.' }
}

Write-Host '== Done' -ForegroundColor Cyan
