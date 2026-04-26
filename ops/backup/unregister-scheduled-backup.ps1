param(
    [string]$TaskName = "PochtaDiplomBackup"
)

$ErrorActionPreference = "Stop"

schtasks /Delete /TN $TaskName /F | Out-Null
Write-Host "Scheduled task '$TaskName' removed"
