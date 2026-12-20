#!/usr/bin/env bash
set -Eeuo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${ENV_FILE:-$ROOT_DIR/backend/.env}"
BACKUP_DIR="${BACKUP_DIR:-$ROOT_DIR/backups/postgres}"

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
TARGET_DB_HOST="${TARGET_DB_HOST:-${DB_HOST:-}}"
: "${TARGET_DB_HOST:?Set TARGET_DB_HOST in the environment or $ENV_FILE}"
: "${DB_PORT:?Set DB_PORT in the environment or $ENV_FILE}"
DB_SSL_MODE="${DB_SSL_MODE:-disable}"
: "${APP_DB_USERNAME:?Set APP_DB_USERNAME in the environment or $ENV_FILE}"
: "${APP_DB_PASSWORD:?Set APP_DB_PASSWORD in the environment or $ENV_FILE}"

for name in auth catalog order payment; do
  expected_name="${name}"
  name_var="$(printf '%s_DB_NAME' "$(printf '%s' "$name" | tr '[:lower:]' '[:upper:]')")"
  [[ "${!name_var:-}" == "$expected_name" ]] || { echo "$name_var must be exactly $expected_name" >&2; exit 1; }
done

mkdir -p -- "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
timestamp="$(TZ=Asia/Kolkata date +%Y%m%d-%H%M%S)"
temporary_file=""
cleanup() {
  if [[ -n "$temporary_file" && -f "$temporary_file" ]]; then
    rm -f -- "$temporary_file"
  fi
}
trap cleanup EXIT

for database in auth catalog order payment; do
  temporary_file="$(mktemp "$BACKUP_DIR/.${database}-${timestamp}.XXXXXX")"
  destination="$BACKUP_DIR/${database}-${timestamp}.dump"

  PGPASSWORD="$APP_DB_PASSWORD" PGSSLMODE="$DB_SSL_MODE" \
    pg_dump --format=custom --no-owner --no-acl \
      --host="$TARGET_DB_HOST" --port="$DB_PORT" --username="$APP_DB_USERNAME" \
      --dbname="$database" > "$temporary_file"
  mv -- "$temporary_file" "$destination"
  temporary_file=""
  chmod 600 "$destination"
  echo "Backed up $database to $destination"

  while IFS= read -r obsolete; do
    [[ -z "$obsolete" ]] || rm -f -- "$obsolete"
  done < <(
    find "$BACKUP_DIR" -maxdepth 1 -type f -name "${database}-*.dump" -printf '%T@ %p\n' |
      sort -nr |
      tail -n +8 |
      cut -d ' ' -f 2-
  )
done
