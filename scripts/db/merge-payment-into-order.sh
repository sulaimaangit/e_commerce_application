#!/usr/bin/env bash
# One-time copy of the retired payment-service database ("payment") into the "order" database, where
# order-service now keeps payments.
#
# Run it once, after the merged order-service has started (so its Flyway migration V9 created the
# payments tables) and after the old payment-service is stopped. Take a backup first:
#   bash scripts/backup-postgres.sh    (and pg_dump the payment database too)
#
# What it copies:
#   payments, payment_webhook_events     -> same tables in "order" (ids kept)
#   processed_events                     -> order's processed_events, keys prefixed "payment:"
#   unexpired idempotency_keys           -> order's idempotency_keys
#   unpublished outbox_events            -> order's outbox_events (published by order-service)
# It refuses to run if "order" already has payments, so it cannot copy twice. The payment database is left
# untouched; drop it yourself once you are satisfied.
set -Eeuo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
ENV_FILE="${ENV_FILE:-$ROOT_DIR/backend/.env}"

if [[ -r "$ENV_FILE" ]]; then
  while IFS= read -r line || [[ -n "$line" ]]; do
    [[ "$line" =~ ^[[:space:]]*# || "$line" != *=* ]] && continue
    key="${line%%=*}"; value="${line#*=}"; value="${value%$'\r'}"
    case "$key" in
      TARGET_DB_HOST|DB_HOST|DB_PORT|DB_SSL_MODE|APP_DB_USERNAME|APP_DB_PASSWORD)
        [[ -z "${!key+x}" ]] && { printf -v "$key" '%s' "$value"; export "$key"; } ;;
    esac
  done < "$ENV_FILE"
fi
TARGET_DB_HOST="${TARGET_DB_HOST:-${DB_HOST:-}}"
[[ "$TARGET_DB_HOST" == host.docker.internal ]] && TARGET_DB_HOST=localhost
: "${TARGET_DB_HOST:?Set TARGET_DB_HOST}" "${DB_PORT:?Set DB_PORT}"
: "${APP_DB_USERNAME:?Set APP_DB_USERNAME}" "${APP_DB_PASSWORD:?Set APP_DB_PASSWORD}"
export PGPASSWORD="$APP_DB_PASSWORD" PGSSLMODE="${DB_SSL_MODE:-disable}"

PSQL=(psql --no-psqlrc -v ON_ERROR_STOP=1 -q -X -h "$TARGET_DB_HOST" -p "$DB_PORT" -U "$APP_DB_USERNAME")
src() { "${PSQL[@]}" -d payment "$@"; }
dst() { "${PSQL[@]}" -d order "$@"; }

existing="$(dst -tAc "SELECT count(*) FROM payments")" || {
  echo "The order database has no payments table yet: start the merged order-service once first." >&2; exit 1; }
[[ "$existing" == 0 ]] || { echo "order.payments already has $existing rows; refusing to copy again." >&2; exit 1; }

copy() { # copy <source select> <target table(columns)>
  src -c "\\copy ($1) TO STDOUT WITH (FORMAT binary)" | dst -c "\\copy $2 FROM STDIN WITH (FORMAT binary)"
}

PAYMENT_COLUMNS="id, order_id, owner_email, amount, currency, status, idempotency_key, gateway_intent_id,
  client_secret, created_at, updated_at, payment_method, provider, paid_at, refund_status, refund_amount,
  refund_reference, refunded_at"
copy "SELECT $PAYMENT_COLUMNS FROM payments ORDER BY id" "payments ($PAYMENT_COLUMNS)"
copy "SELECT event_id, processed_at FROM payment_webhook_events" "payment_webhook_events (event_id, processed_at)"
copy "SELECT 'payment:' || event_id, processed_at FROM processed_events" "processed_events (event_id, processed_at)"
IDEMPOTENCY_COLUMNS="idempotency_key, user_id, endpoint, request_hash, status, response_status, response_body,
  created_at, expires_at"
copy "SELECT $IDEMPOTENCY_COLUMNS FROM idempotency_keys WHERE expires_at > now()" \
  "idempotency_keys ($IDEMPOTENCY_COLUMNS)"
OUTBOX_COLUMNS="aggregate_type, aggregate_id, topic, event_type, payload, created_at, next_attempt_at, attempts"
copy "SELECT $OUTBOX_COLUMNS FROM outbox_events WHERE published_at IS NULL ORDER BY id" \
  "outbox_events ($OUTBOX_COLUMNS)"

# new payments must not reuse a copied id
dst -c "SELECT setval(pg_get_serial_sequence('payments', 'id'), GREATEST((SELECT max(id) FROM payments), 1))" >/dev/null

for table in payments payment_webhook_events; do
  echo "$table: payment=$(src -tAc "SELECT count(*) FROM $table") order=$(dst -tAc "SELECT count(*) FROM $table")"
done
echo "Done. The payment database was not changed."
