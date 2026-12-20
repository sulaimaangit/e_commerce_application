#!/usr/bin/env bash
set -Eeuo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
COMPOSE_FILE="${COMPOSE_FILE:-$ROOT_DIR/backend/docker-compose.yml}"
ENV_FILE="${ENV_FILE:-$ROOT_DIR/backend/.env}"

if [[ $# -ne 2 ]]; then
  echo "Usage: $0 <custom-format-dump> <new-target-database>" >&2
  exit 2
fi

dump_file="$(cd -- "$(dirname -- "$1")" && pwd)/$(basename -- "$1")"
target_database="$2"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Environment file not found: $ENV_FILE" >&2
  exit 1
fi
if [[ ! -r "$dump_file" ]]; then
  echo "Dump file is not readable: $dump_file" >&2
  exit 1
fi
if [[ ! "$target_database" =~ ^[a-z][a-z0-9_]{0,62}$ ]]; then
  echo "Target database must start with a lowercase letter and contain only lowercase letters, digits, or underscores." >&2
  exit 2
fi

docker_env_file="$ENV_FILE"
docker_compose_file="$COMPOSE_FILE"
if command -v wslpath >/dev/null 2>&1 && [[ "$ENV_FILE" == /mnt/* ]]; then
  docker_env_file="$(wslpath -w "$ENV_FILE" | sed 's|\\|/|g')"
  docker_compose_file="$(wslpath -w "$COMPOSE_FILE" | sed 's|\\|/|g')"
fi
compose=(docker compose --env-file "$docker_env_file" -f "$docker_compose_file")

"${compose[@]}" exec -T postgres sh -c \
  'PGPASSWORD="$POSTGRES_PASSWORD" pg_restore --list' < "$dump_file" > /dev/null

if ! "${compose[@]}" exec -T postgres sh -c \
  'PGPASSWORD="$POSTGRES_PASSWORD" createdb --username="$POSTGRES_USER" "$1"' \
  sh "$target_database"; then
  echo "Could not create target database. It may already exist; existing databases are never overwritten." >&2
  exit 1
fi

"${compose[@]}" exec -T postgres sh -c \
  'PGPASSWORD="$POSTGRES_PASSWORD" pg_restore --exit-on-error --single-transaction --no-owner --no-acl --username="$POSTGRES_USER" --dbname="$1"' \
  sh "$target_database" < "$dump_file"

echo "Restored $dump_file into new database $target_database"
