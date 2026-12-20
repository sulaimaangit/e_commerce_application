$ErrorActionPreference = 'Stop'

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$EnvFile = if ($env:ENV_FILE) { $env:ENV_FILE } else { Join-Path $RootDir 'backend\.env' }
$ComposeFile = if ($env:COMPOSE_FILE) { $env:COMPOSE_FILE } else { Join-Path $RootDir 'backend\docker-compose.yml' }
$BackupDir = if ($env:BACKUP_DIR) { $env:BACKUP_DIR } else { Join-Path $RootDir 'backups\postgres-migration' }

if (-not (Test-Path -LiteralPath $EnvFile -PathType Leaf)) {
    throw "Environment file not found: $EnvFile"
}

$DatabaseVariables = @(
    'TARGET_DB_HOST', 'DB_HOST', 'DB_PORT', 'DB_SSL_MODE', 'POSTGRES_USER',
    'APP_DB_USERNAME', 'APP_DB_PASSWORD',
    'AUTH_DB_NAME', 'CATALOG_DB_NAME', 'ORDER_DB_NAME', 'PAYMENT_DB_NAME'
)

foreach ($line in Get-Content -LiteralPath $EnvFile) {
    if ($line -match '^\s*#' -or $line -notmatch '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
        continue
    }
    $key = $Matches[1]
    if ($DatabaseVariables -notcontains $key -or [Environment]::GetEnvironmentVariable($key, 'Process')) {
        continue
    }
    $value = $Matches[2].TrimEnd("`r")
    if ($value.Length -ge 2 -and (($value.StartsWith('"') -and $value.EndsWith('"')) -or
            ($value.StartsWith("'") -and $value.EndsWith("'")))) {
        $value = $value.Substring(1, $value.Length - 2)
    }
    [Environment]::SetEnvironmentVariable($key, $value, 'Process')
}

$TargetHost = if ($env:TARGET_DB_HOST) { $env:TARGET_DB_HOST } elseif ($env:DB_HOST) { $env:DB_HOST } else { 'localhost' }
if (-not $env:DB_PORT) { throw "Set DB_PORT in $EnvFile." }
if (-not $env:POSTGRES_USER) { throw "Set POSTGRES_USER in $EnvFile for the source container." }
if (-not $env:APP_DB_USERNAME -or -not $env:APP_DB_PASSWORD) {
    throw "Set APP_DB_USERNAME and APP_DB_PASSWORD in $EnvFile."
}
if ($env:AUTH_DB_NAME -ne 'auth' -or $env:CATALOG_DB_NAME -ne 'catalog' -or
    $env:ORDER_DB_NAME -ne 'order' -or $env:PAYMENT_DB_NAME -ne 'payment') {
    throw 'Target DB names must be exactly auth, catalog, order, and payment.'
}

New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null
$Timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$RemoteSuffix = [Guid]::NewGuid().ToString('N')
$RemoteCount = "/tmp/ecommerce-count-$RemoteSuffix.sql"
$RemoteDump = "/tmp/ecommerce-migration-$RemoteSuffix.dump"
$CountSql = Join-Path $env:TEMP "ecommerce-count-$RemoteSuffix.sql"
$CountSqlText = @'
SELECT format(
  'SELECT %L || ''|'' || count(*)::text FROM %I.%I',
  table_schema || '.' || table_name, table_schema, table_name)
FROM information_schema.tables
WHERE table_schema NOT IN ('pg_catalog', 'information_schema')
  AND table_type = 'BASE TABLE'
ORDER BY table_schema, table_name
\gexec
'@
[System.IO.File]::WriteAllText($CountSql, $CountSqlText, (New-Object System.Text.UTF8Encoding($false)))

function Invoke-Compose {
    param([string[]]$ComposeArgs)
    $output = & docker compose --env-file $EnvFile --file $ComposeFile --profile local-db-container @ComposeArgs
    if ($LASTEXITCODE -ne 0) {
        throw "docker compose $($ComposeArgs -join ' ') failed with exit code $LASTEXITCODE."
    }
    return $output
}

function Get-TargetTableCount {
    param([string]$Database, [string]$Username, [string]$Password)
    $oldPassword = $env:PGPASSWORD
    $oldSslMode = $env:PGSSLMODE
    try {
        $env:PGPASSWORD = $Password
        $env:PGSSLMODE = if ($env:DB_SSL_MODE) { $env:DB_SSL_MODE } else { 'disable' }
        $result = & psql -X -qAt --host=$TargetHost --port=$env:DB_PORT --username=$Username `
            --dbname="$Database" --command="SELECT count(*) FROM information_schema.tables WHERE table_schema NOT IN ('pg_catalog','information_schema') AND table_type='BASE TABLE';"
        if ($LASTEXITCODE -ne 0) { throw "Unable to inspect target database $Database." }
        return "$result".Trim()
    }
    finally {
        $env:PGPASSWORD = $oldPassword
        $env:PGSSLMODE = $oldSslMode
    }
}

try {
    Invoke-Compose @('exec', '-T', 'postgres', 'pg_isready', "--username=$env:POSTGRES_USER", '--dbname=postgres') | Out-Null
    Invoke-Compose @('cp', $CountSql, "postgres:$RemoteCount") | Out-Null

    $Mappings = @(
        @{ Source = 'Users'; Target = 'auth' },
        @{ Source = 'Catalog'; Target = 'catalog' },
        @{ Source = 'Orders'; Target = 'order' },
        @{ Source = 'Payments'; Target = 'payment' }
    )

    foreach ($mapping in $Mappings) {
        $username = $env:APP_DB_USERNAME
        $password = $env:APP_DB_PASSWORD

        if ((Get-TargetTableCount $mapping.Target $username $password) -ne '0') {
            throw "Target database $($mapping.Target) is not empty; refusing to overwrite existing data."
        }

        $sourceCounts = @(
            Invoke-Compose @('exec', '-T', 'postgres', 'sh', '-ec',
                'PGPASSWORD="$POSTGRES_PASSWORD" psql -X -qAt --username="$POSTGRES_USER" --dbname="$1" --file="$2"',
                'sh', $mapping.Source, $RemoteCount) |
                ForEach-Object { "$_".Trim() } | Where-Object { $_ } | Sort-Object
        )

        Invoke-Compose @('exec', '-T', 'postgres', 'sh', '-ec',
            'PGPASSWORD="$POSTGRES_PASSWORD" pg_dump --format=custom --no-owner --no-acl --username="$POSTGRES_USER" --dbname="$1" --file="$2"',
            'sh', $mapping.Source, $RemoteDump) | Out-Null

        $dumpFile = Join-Path $BackupDir "$($mapping.Target)-$Timestamp.dump"
        Invoke-Compose @('cp', "postgres:$RemoteDump", $dumpFile) | Out-Null

        $oldPassword = $env:PGPASSWORD
        $oldSslMode = $env:PGSSLMODE
        try {
            $env:PGPASSWORD = $password
            $env:PGSSLMODE = if ($env:DB_SSL_MODE) { $env:DB_SSL_MODE } else { 'disable' }
            & pg_restore --exit-on-error --single-transaction --no-owner --no-acl `
                --host=$TargetHost --port=$env:DB_PORT --username=$username "--dbname=$($mapping.Target)" $dumpFile
            if ($LASTEXITCODE -ne 0) { throw "Restore failed for $($mapping.Source) -> $($mapping.Target)." }

            $targetCounts = @(
                & psql -X -qAt --host=$TargetHost --port=$env:DB_PORT --username=$username `
                    "--dbname=$($mapping.Target)" --file=$CountSql |
                    ForEach-Object { "$_".Trim() } | Where-Object { $_ } | Sort-Object
            )
            if ($LASTEXITCODE -ne 0) { throw "Unable to count rows in target database $($mapping.Target)." }
        }
        finally {
            $env:PGPASSWORD = $oldPassword
            $env:PGSSLMODE = $oldSslMode
        }

        $difference = Compare-Object -ReferenceObject $sourceCounts -DifferenceObject $targetCounts
        if ($difference) {
            $difference | Format-Table | Out-String | Write-Error
            throw "Row-count verification failed for $($mapping.Source) -> $($mapping.Target); dump retained at $dumpFile."
        }
        Write-Host "Migrated $($mapping.Source) -> $($mapping.Target); table row counts match. Dump: $dumpFile"
    }
}
finally {
    Remove-Item -LiteralPath $CountSql -ErrorAction SilentlyContinue
    try {
        Invoke-Compose @('exec', '-T', 'postgres', 'rm', '-f', $RemoteCount, $RemoteDump) | Out-Null
    }
    catch {
        Write-Warning "Could not remove temporary files from the source container: $($_.Exception.Message)"
    }
}
