param(
    [string]$BackupRoot = "E:\\pochta-backups",
    [string]$Timestamp = $(Get-Date -Format "yyyyMMdd_HHmmss"),
    [int]$RetentionDays = 14
)

$ErrorActionPreference = "Stop"

$target = Join-Path $BackupRoot $Timestamp
New-Item -ItemType Directory -Path $target -Force | Out-Null

Write-Host "Backup target: $target"

$dbDump = Join-Path $target "postgres.sql"
docker exec pochta-postgres pg_dumpall -U pochta | Out-File -FilePath $dbDump -Encoding utf8
Write-Host "PostgreSQL dump saved: $dbDump"

$minioArchive = Join-Path $target "minio_attachments.tar"
docker run --rm --volumes-from pochta-minio -v "${target}:/backup" alpine sh -c "cd /data && tar -cf /backup/minio_attachments.tar ."
Write-Host "MinIO archive saved: $minioArchive"

$manifest = Join-Path $target "manifest.txt"
$dbHash = (Get-FileHash -Path $dbDump -Algorithm SHA256).Hash
$minioHash = (Get-FileHash -Path $minioArchive -Algorithm SHA256).Hash
@(
    "timestamp=$Timestamp"
    "postgres_dump=postgres.sql"
    "minio_archive=minio_attachments.tar"
    "postgres_sha256=$dbHash"
    "minio_sha256=$minioHash"
    "rpo_target=15m"
    "rto_target=60m"
) | Set-Content -Path $manifest -Encoding utf8

if ($RetentionDays -gt 0) {
    $threshold = (Get-Date).AddDays(-$RetentionDays)
    Get-ChildItem -Path $BackupRoot -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.LastWriteTime -lt $threshold } |
            ForEach-Object {
                Remove-Item -LiteralPath $_.FullName -Recurse -Force
                Write-Host "Removed old backup: $($_.FullName)"
            }
}

Write-Host "Backup completed."
