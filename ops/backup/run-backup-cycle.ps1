param(
    [string]$BackupRoot = "E:\\pochta-backups",
    [int]$RetentionDays = 14,
    [switch]$VerifyAfterBackup = $true,
    [switch]$DeepPostgresRestoreCheck = $false
)

$ErrorActionPreference = "Stop"

$backupScript = Join-Path $PSScriptRoot "backup.ps1"
$verifyScript = Join-Path $PSScriptRoot "verify-backup.ps1"
$timestamp = Get-Date -Format "yyyyMMdd_HHmmss"

& $backupScript -BackupRoot $BackupRoot -Timestamp $timestamp -RetentionDays $RetentionDays

if ($VerifyAfterBackup) {
    $backupPath = Join-Path $BackupRoot $timestamp
    if ($DeepPostgresRestoreCheck) {
        & $verifyScript -BackupPath $backupPath -CheckPostgresRestore -CheckMinioArchive
    } else {
        & $verifyScript -BackupPath $backupPath -CheckPostgresRestore:$false -CheckMinioArchive
    }
}

Write-Host "Backup cycle completed."
