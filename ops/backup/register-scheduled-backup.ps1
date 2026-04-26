param(
    [string]$TaskName = "PochtaDiplomBackup",
    [string]$BackupRoot = "E:\\pochta-backups",
    [string]$DailyAt = "02:30",
    [int]$RetentionDays = 14,
    [switch]$VerifyAfterBackup = $true,
    [switch]$DeepPostgresRestoreCheck = $false,
    [ValidateSet("DAILY", "HOURLY")]
    [string]$Schedule = "DAILY",
    [int]$EveryHours = 6
)

$ErrorActionPreference = "Stop"

$cycleScript = Join-Path $PSScriptRoot "run-backup-cycle.ps1"
if (!(Test-Path -LiteralPath $cycleScript)) {
    throw "run-backup-cycle.ps1 not found: $cycleScript"
}

$hhmm = $DailyAt -match "^\d{2}:\d{2}$"
if (-not $hhmm) {
    throw "DailyAt must be HH:mm, example: 02:30"
}

$verifySwitch = if ($VerifyAfterBackup) { '$true' } else { '$false' }
$deepCheckSwitch = if ($DeepPostgresRestoreCheck) { '$true' } else { '$false' }
$taskCommand = "pwsh -NoProfile -ExecutionPolicy Bypass -File `"$cycleScript`" -BackupRoot `"$BackupRoot`" -RetentionDays $RetentionDays -VerifyAfterBackup:$verifySwitch -DeepPostgresRestoreCheck:$deepCheckSwitch"

if ($Schedule -eq "DAILY") {
    schtasks /Create /TN $TaskName /SC DAILY /ST $DailyAt /TR $taskCommand /F | Out-Null
    Write-Host "Scheduled task '$TaskName' created: DAILY at $DailyAt"
} else {
    if ($EveryHours -lt 1 -or $EveryHours -gt 23) {
        throw "EveryHours must be in range 1..23"
    }
    schtasks /Create /TN $TaskName /SC HOURLY /MO $EveryHours /TR $taskCommand /F | Out-Null
    Write-Host "Scheduled task '$TaskName' created: every $EveryHours hour(s)"
}

Write-Host "Backup root: $BackupRoot"
Write-Host "Retention days: $RetentionDays"
Write-Host "Verify after backup: $VerifyAfterBackup"
Write-Host "Deep postgres restore check: $DeepPostgresRestoreCheck"
