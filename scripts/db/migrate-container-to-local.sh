#!/usr/bin/env bash
set -Eeuo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
ENV_FILE="${ENV_FILE:-$ROOT_DIR/backend/.env}"
COMPOSE_FILE="${COMPOSE_FILE:-$ROOT_DIR/backend/docker-compose.yml}"
BACKUP_DIR="${BACKUP_DIR:-$ROOT_DIR/backups/postgres-migration}"

load_database_environment() {
  [[ -r "$ENV_FILE" ]] || { echo "Environment file not found: $ENV_FILE" >&2; exit 1; }
  while IFS= read -r line || [[ -n "$line" ]]; do
    [[ "$line" =~ ^[[:space:]]*# || "$line" != *=* ]] && continue
    key="${line%%=*}"
    value="${line#*=}"
    case "$key" in
      TARGET_DB_HOST|DB_HOST|DB_PORT|DB_SSL_MODE|POSTGRES_USER|APP_DB_USERNAME|APP_DB_PASSWORD|AUTH_DB_NAME|CATALOG_DB_NAME|ORDER_DB_NAME|PAYMENT_DB_NAME)
        if [[ -z "${!key+x}" ]]; then
          value="${value%$'\r'}"
          if [[ "$value" == \"*\" && "$value" == *\" ]]; then value="${value:1:${#value}-2}; fi
          if [[ "$value" == \'*\' && "$value" == *\' ]]; then value="${value:1:${#value}-2}; fi
          printf -v "$key" '%s' "$value"
          export "$key"
        fi
        ;;
    esac
  done < "$ENV_FILE"
}

load_database_environment
TARGET_DB_HOST="${TARGET_DB_HOST:-localhost}"
: "${DB_PORT:?Set DB_PORT in $ENV_FILE}"
: "${POSTGRES_USER:?Set POSTGRES_USER in $ENV_FILE}"
: "${APP_DB_USERNAME:?Set APP_DB_USERNAME in $ENV_FILE}"
: "${APP_DB_PASSWORD:?Set APP_DB_PASSWORD in $ENV_FILE}"
: "${AUTH_DB_NAME:?Set AUTH_DB_NAME=auth}"
: "${CATALOG_DB_NAME:?Set CATALOG_DB_NAME=catalog}"
: "${ORDER_DB_NAME:?Set ORDER_DB_NAME=order}"
: "${PAYMENT_DB_NAME:?Set PAYMENT_DB_NAME=payment}"
[[ "$AUTH_DB_NAME" == auth && "$CATALOG_DB_NAME" == catalog && "$ORDER_DB_NAME" == order && "$PAYMENT_DB_NAME" == payment ]] || {
  echo "Target DB names must be auth, catalog, order, and payment." >&2
  exit 1
}

mkdir -p -- "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
timestamp="$(TZ=Asia/Kolkata date +%Y%m%d-%H%M%S)"
temporary_dir="$(mktemp -d "$BACKUP_DIR/.migration-${timestamp}.XXXXXX")"
remote_count="/tmp/ecommerce-count-${timestamp}-$$.sql"
remote_dump="/tmp/ecommerce-migration-${timestamp}-$$.dump"
compose=(docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" --profile local-db-container)
count_sql="$temporary_dir/count-tables.sql"
cat > "$count_sql" <<'SQL'
SELECT format(
  'SELECT %L || ''|'' || count(*)::text FROM %I.%I',
  table_schema || '.' || table_name, table_schema, table_name)
FROM information_schema.tables
WHERE table_schema NOT IN ('pg_catalog', 'information_schema')
  AND table_type = 'BASE TABLE'
ORDER BY table_schema, table_name
\gexec
SQL
cleanup() {
  rm -f -- "$count_sql"
  rmdir -- "$temporary_dir"
  if "${compose[@]}" exec -T postgres rm -f "$remote_count" "$remote_dump" >/dev/null 2>&1; then
    :
  fi
}
trap cleanup EXIT

"${compose[@]}" exec -T postgres pg_isready --username="$POSTGRES_USER" --dbname=postgres >/dev/null
"${compose[@]}" cp "$count_sql" "postgres:$remote_count" >/dev/null

legacy_databases=(Users Catalog Orders Payments)
target_databases=(auth catalog order payment)

for index in "${!legacy_databases[@]}"; do
  source_database="${legacy_databases[$index]}"
  target_database="${target_databases[$index]}"
  table_count="$(
    PGPASSWORD="$APP_DB_PASSWORD" PGSSLMODE="${DB_SSL_MODE:-disable}" \
      psql -X -qAt --host="$TARGET_DB_HOST" --port="$DB_PORT" \
        --username="$APP_DB_USERNAME" --dbname="$target_database" \
        --command="SELECT count(*) FROM information_schema.tables WHERE table_schema NOT IN ('pg_catalog','information_schema') AND table_type='BASE TABLE';"
  )"
  if [[ "$table_count" != "0" ]]; then
    echo "Target database $target_database is not empty; refusing to overwrite existing data." >&2
    exit 1
  fi

  source_counts="$("${compose[@]}" exec -T postgres sh -ec '
    PGPASSWORD="$POSTGRES_PASSWORD" psql -X -qAt --username="$POSTGRES_USER" --dbname="$1" --file="$2"
  ' sh "$source_database" "$remote_count" | LC_ALL=C sort)"

  "${compose[@]}" exec -T postgres sh -ec '
    PGPASSWORD="$POSTGRES_PASSWORD" pg_dump --format=custom --no-owner --no-acl \
      --username="$POSTGRES_USER" --dbname="$1" --file="$2"
  ' sh "$source_database" "$remote_dump"
  dump_file="$BACKUP_DIR/${target_database}-${timestamp}.dump"
  "${compose[@]}" cp "postgres:$remote_dump" "$dump_file" >/dev/null
  chmod 600 "$dump_file"

  PGPASSWORD="$APP_DB_PASSWORD" PGSSLMODE="${DB_SSL_MODE:-disable}" \
    pg_restore --exit-on-error --single-transaction --no-owner --no-acl \
      --host="$TARGET_DB_HOST" --port="$DB_PORT" --username="$APP_DB_USERNAME" \
      --dbname="$target_database" "$dump_file"

  target_counts="$(
    PGPASSWORD="$APP_DB_PASSWORD" PGSSLMODE="${DB_SSL_MODE:-disable}" \
      psql -X -qAt --host="$TARGET_DB_HOST" --port="$DB_PORT" \
        --username="$APP_DB_USERNAME" --dbname="$target_database" --file="$count_sql" |
      LC_ALL=C sort
  )"
  if ! diff -u <(printf '%s\n' "$source_counts") <(printf '%s\n' "$target_counts"); then
    echo "Row-count verification failed for $source_database -> $target_database; dump retained at $dump_file." >&2
    exit 1
  fi
  echo "Migrated $source_database -> $target_database; table row counts match. Dump: $dump_file"
done
