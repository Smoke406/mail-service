param(
    [Parameter(Mandatory = $true)]
    [string]$BackupPath
)

$ErrorActionPreference = "Stop"

$dbDump = Join-Path $BackupPath "postgres.sql"
$minioArchive = Join-Path $BackupPath "minio_attachments.tar"

if (!(Test-Path $dbDump)) {
    throw "PostgreSQL dump not found: $dbDump"
}
if (!(Test-Path $minioArchive)) {
    throw "MinIO archive not found: $minioArchive"
}

Write-Host "Restoring PostgreSQL from: $dbDump"
Get-Content $dbDump | docker exec -i pochta-postgres psql -U pochta postgres

Write-Host "Restoring MinIO attachments from: $minioArchive"
docker run --rm --volumes-from pochta-minio -v "${BackupPath}:/backup" alpine sh -c "rm -rf /data/* && cd /data && tar -xf /backup/minio_attachments.tar"

Write-Host "Restore completed."
