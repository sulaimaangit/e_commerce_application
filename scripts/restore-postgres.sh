#!/usr/bin/env bash
set -Eeuo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${ENV_FILE:-$ROOT_DIR/backend/.env}"

load_database_environment() {
  [[ -r "$ENV_FILE" ]] || return 0
  while IFS= read -r line || [[ -n "$line" ]]; do
    [[ "$line" =~ ^[[:space:]]*# || "$line" != *=* ]] && continue
    key="${line%%=*}"
    value="${line#*=}"
    case "$key" in
      TARGET_DB_HOST|DB_HOST|DB_PORT|DB_SSL_MODE|APP_DB_USERNAME|APP_DB_PASSWORD|AUTH_DB_NAME|CATALOG_DB_NAME|ORDER_DB_NAME|PAYMENT_DB_NAME)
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
if [[ $# -ne 2 ]]; then
  echo "Usage: $0 <custom-format-dump> <auth|catalog|order|payment>" >&2
  exit 2
fi

dump_file="$(cd -- "$(dirname -- "$1")" && pwd)/$(basename -- "$1")"
target_database="$2"
case "$target_database" in
  auth|catalog|order|payment) ;;
  *) echo "Target database must be exactly auth, catalog, order, or payment." >&2; exit 2 ;;
esac
[[ -r "$dump_file" ]] || { echo "Dump file is not readable: $dump_file" >&2; exit 1; }

upper="$(printf '%s' "$target_database" | tr '[:lower:]' '[:upper:]')"
name_var="${upper}_DB_NAME"
[[ "${!name_var:-}" == "$target_database" ]] || { echo "$name_var must be exactly $target_database" >&2; exit 1; }
: "${TARGET_DB_HOST:=${DB_HOST:-}}"
: "${TARGET_DB_HOST:?Set TARGET_DB_HOST in the environment or $ENV_FILE}"
: "${DB_PORT:?Set DB_PORT in the environment or $ENV_FILE}"
: "${APP_DB_USERNAME:?Set APP_DB_USERNAME in the environment or $ENV_FILE}"
: "${APP_DB_PASSWORD:?Set APP_DB_PASSWORD in the environment or $ENV_FILE}"
DB_SSL_MODE="${DB_SSL_MODE:-disable}"

PGPASSWORD="$APP_DB_PASSWORD" PGSSLMODE="$DB_SSL_MODE" \
  pg_restore --list "$dump_file" > /dev/null

table_count="$(
  PGPASSWORD="$APP_DB_PASSWORD" PGSSLMODE="$DB_SSL_MODE" \
    psql -X -qAt --host="$TARGET_DB_HOST" --port="$DB_PORT" \
      --username="$APP_DB_USERNAME" --dbname="$target_database" \
      --command="SELECT count(*) FROM information_schema.tables WHERE table_schema NOT IN ('pg_catalog','information_schema') AND table_type='BASE TABLE';"
)"
if [[ "$table_count" != "0" ]]; then
  echo "Target database $target_database is not empty; refusing to overwrite existing data." >&2
  exit 1
fi

PGPASSWORD="$APP_DB_PASSWORD" PGSSLMODE="$DB_SSL_MODE" \
  pg_restore --exit-on-error --single-transaction --no-owner --no-acl \
    --host="$TARGET_DB_HOST" --port="$DB_PORT" --username="$APP_DB_USERNAME" \
    --dbname="$target_database" "$dump_file"

echo "Restored $dump_file into empty database $target_database"
