#!/usr/bin/env bash
set -Eeuo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
COMPOSE_FILE="${COMPOSE_FILE:-$ROOT_DIR/backend/docker-compose.yml}"
ENV_FILE="${ENV_FILE:-$ROOT_DIR/backend/.env}"
BACKUP_DIR="${BACKUP_DIR:-$ROOT_DIR/backups/postgres}"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Environment file not found: $ENV_FILE" >&2
  exit 1
fi

mkdir -p -- "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
timestamp="$(TZ=Asia/Kolkata date +%Y%m%d-%H%M%S)"
docker_env_file="$ENV_FILE"
docker_compose_file="$COMPOSE_FILE"
if command -v wslpath >/dev/null 2>&1 && [[ "$ENV_FILE" == /mnt/* ]]; then
  docker_env_file="$(wslpath -w "$ENV_FILE" | sed 's|\\|/|g')"
  docker_compose_file="$(wslpath -w "$COMPOSE_FILE" | sed 's|\\|/|g')"
fi
compose=(docker compose --env-file "$docker_env_file" -f "$docker_compose_file")
temporary_file=""
cleanup() {
  if [[ -n "$temporary_file" ]]; then
    rm -f -- "$temporary_file"
  fi
}
trap cleanup EXIT

for database in Users Catalog Orders Payments; do
  destination="$BACKUP_DIR/${database}-${timestamp}.dump"
  temporary_file="$(mktemp "$BACKUP_DIR/.${database}-${timestamp}.XXXXXX")"

  "${compose[@]}" exec -T postgres sh -c \
    'PGPASSWORD="$POSTGRES_PASSWORD" pg_dump --format=custom --no-owner --no-acl --username="$POSTGRES_USER" --dbname="$1"' \
    sh "$database" > "$temporary_file"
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
