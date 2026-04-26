param(
    [Parameter(Mandatory = $true)]
    [string]$BackupPath,
    [switch]$CheckPostgresRestore = $true,
    [switch]$CheckMinioArchive = $true,
    [string]$PostgresContainer = "pochta-postgres"
)

$ErrorActionPreference = "Stop"

$dbDump = Join-Path $BackupPath "postgres.sql"
$minioArchive = Join-Path $BackupPath "minio_attachments.tar"
$manifest = Join-Path $BackupPath "manifest.txt"

if (!(Test-Path -LiteralPath $dbDump)) {
    throw "PostgreSQL dump not found: $dbDump"
}
if (!(Test-Path -LiteralPath $minioArchive)) {
    throw "MinIO archive not found: $minioArchive"
}

if (Test-Path -LiteralPath $manifest) {
    $lines = Get-Content -LiteralPath $manifest
    $kv = @{}
    foreach ($line in $lines) {
        if ($line -match "^\s*([^=]+)=(.*)$") {
            $kv[$matches[1]] = $matches[2]
        }
    }
    if ($kv.ContainsKey("postgres_sha256")) {
        $actual = (Get-FileHash -Path $dbDump -Algorithm SHA256).Hash
        if ($actual -ne $kv["postgres_sha256"]) {
            throw "postgres.sql checksum mismatch"
        }
    }
    if ($kv.ContainsKey("minio_sha256")) {
        $actual = (Get-FileHash -Path $minioArchive -Algorithm SHA256).Hash
        if ($actual -ne $kv["minio_sha256"]) {
            throw "minio_attachments.tar checksum mismatch"
        }
    }
}

if ($CheckMinioArchive) {
    Write-Host "Checking MinIO archive integrity..."
    docker run --rm -v "${BackupPath}:/backup" alpine sh -c "tar -tf /backup/minio_attachments.tar >/dev/null"
    Write-Host "MinIO archive is valid"
}

if ($CheckPostgresRestore) {
    Write-Host "Checking PostgreSQL restore to temporary DB..."
    $tmpDb = "restore_check_" + (Get-Date -Format "yyyyMMddHHmmss")
    docker exec $PostgresContainer psql -U pochta -d postgres -c "CREATE DATABASE $tmpDb;" | Out-Null
    try {
        Get-Content -LiteralPath $dbDump | docker exec -i $PostgresContainer psql -U pochta -d $tmpDb | Out-Null
        $tableCount = docker exec $PostgresContainer psql -U pochta -d $tmpDb -tAc "select count(*) from information_schema.tables where table_schema='public';"
        if ([int]$tableCount -le 0) {
            throw "Temporary restore DB has no tables"
        }
        Write-Host "PostgreSQL restore check passed (tables: $tableCount)"
    } finally {
        docker exec $PostgresContainer psql -U pochta -d postgres -c "DROP DATABASE IF EXISTS $tmpDb;" | Out-Null
    }
}

Write-Host "Backup verification completed."
