# E-commerce microservices

Java 21 / Spring Boot 4.0.7 Gradle multi-project e-commerce backend. Services register with Eureka, use a shared development PostgreSQL server with a separate database per data-owning service, and exchange Saga events through Kafka. Cart data is stored in the order database. Use the API Gateway at `http://localhost:8080` for application requests.

## Repository layout

The backend source, Gradle wrapper, services, Docker Compose file, Dockerfiles, and Postman assets are under `backend/`. The root contains this README, the root `.gitignore`, and Git metadata.

The Angular application is under `frontend/`.

## Services

The storefront and checkout target the Indian market: catalog and order amounts are in INR, the UI uses the `en-IN` locale, and displayed dates use India Standard Time (`Asia/Kolkata`). No currency conversion or tax calculation is applied.

| Service | Purpose | Container port | Compose host port |
| --- | --- | ---: | ---: |
| registry-service | Eureka registry | 8761 | internal only |
| gateway-service | JWT validation, authorization, routing | 8080 | 8080 |
| auth-service | Registration, login, refresh, bootstrap admin, customer profiles and addresses | 8083 | internal only |
| catalog-service | Product, category, stock, and inventory reservations | 8081 | internal only |
| order-service | Orders, PostgreSQL carts, sales, and notifications | 8087 | internal only |
| payment-service | Test payment intents and signed webhooks | 8088 | internal only |
| PostgreSQL | Per-service databases | 5432 | internal only |
| Kafka | Saga event broker | 9092 | internal only |

PostgreSQL is one container hosting four active databases: `Users`, `Catalog`, `Orders`, and `Payments`. The existing database names and PostgreSQL 18 image are retained to preserve compatibility with the current persisted volume; changing database names or downgrading the PostgreSQL major version requires an explicit data migration. Existing initialized volumes may also retain legacy databases; this phase does not drop them. Authentication, customer profiles, and addresses use `Users`; products and inventory use `Catalog`; carts, orders, and sales use `Orders`; payments use `Payments`. Existing deployments still need the earlier documented profile, catalog/inventory, sales, and cart data migrations. No currency-column migration is needed for the single-currency INR catalog/order model; payment rows continue to record their currency explicitly.

## Requirements

- Docker Desktop (or Docker Engine) with Compose v2
- Java 21 and the Gradle wrapper for local builds
- Docker memory limits: 384 MiB per Java service (256 MiB for Eureka), 256 MiB for PostgreSQL, and 512 MiB for Kafka
- Optional: Stripe CLI and Stripe test credentials for real test-mode payment confirmation

## Start the full stack

From the repository root, create `backend/.env` using the variables shown in the Development configuration section below.

```sh
cd backend
docker compose config --quiet
docker compose up --build -d
docker compose ps
docker stats --no-stream
docker images
```

Only the gateway publishes a host port; services, PostgreSQL, and Kafka are reachable only on the Compose network. Each Spring service has a health check, and startup waits for its dependencies to become healthy. Java services use layered Spring Boot jars in non-root JRE Alpine images. PostgreSQL's initialization scripts create the four service databases only when the data volume is initialized for the first time; they do not run against an existing volume. The existing PostgreSQL 18 volume is intentionally retained rather than attempting an unsafe major-version downgrade. Services run Flyway migrations where configured. Check startup and consumer logs with:

Compose limits Java heap sizing to 50% of each container's memory limit. The registry remains enabled; only its Compose `local` profile disables Eureka self-preservation and shortens the response-cache and eviction intervals. Eureka clients renew leases every 10 seconds with a 30-second expiration.

```sh
docker compose logs -f gateway-service auth-service catalog-service order-service payment-service
```

Stop the containers while keeping local database data:

```sh
docker compose down
```

To reset the local data as well:

```sh
docker compose down -v
```

`down -v` deletes the local PostgreSQL volume, including registered accounts and orders.

## Development configuration

Compose credentials are read from `backend/.env`; it is ignored by Git. Start with `Copy-Item backend/.env.example backend/.env` on Windows or `cp backend/.env.example backend/.env` on Linux/macOS, then replace the fake values. When reusing an initialized database volume, keep `POSTGRES_USER` and `POSTGRES_PASSWORD` aligned with its existing database role: the PostgreSQL image does not rotate credentials on an existing volume. Set a strong PostgreSQL password, a base64-encoded JWT signing key of at least 48 bytes, and a strong bootstrap-admin password before starting a fresh stack:

```dotenv
POSTGRES_USER=postgres
POSTGRES_PASSWORD=<strong-database-password>
JWT_SECRET=<base64-encoded-secret-of-at-least-48-bytes>
JWT_EXPIRATION_MS=900000
JWT_REFRESH_EXPIRATION_MS=604800000
AUTH_REFRESH_COOKIE_ENABLED=true
AUTH_REFRESH_COOKIE_SECURE=false
ADMIN_EMAIL=admin@example.com
ADMIN_PASSWORD=<strong-admin-password>
SPRING_PROFILES_ACTIVE=filelog
APP_LOG_DIR=/logs
CORS_ORIGINS=http://localhost:3000,http://localhost:5173
IDEMPOTENCY_REQUIRED=false
PAYMENT_PROVIDER=stub
STRIPE_SECRET_KEY=
STRIPE_WEBHOOK_SECRET=
WEBHOOK_TOLERANCE_SECONDS=300
```

Normal registration creates a `ROLE_USER`; it cannot create an admin.

### Daily file logging

Console logging remains enabled by default. For local `bootRun` sessions, enable the optional `filelog` profile and choose a log directory:

```powershell
$env:SPRING_PROFILES_ACTIVE = "filelog"
$env:APP_LOG_DIR = "logs"
.\gradlew.bat :order-service:bootRun
```

The service writes `<spring.application.name>-dd-MM-yyyy-log.txt` under `APP_LOG_DIR` (default `logs`). A restart on the same day appends to that day's file; a running service rolls to a new date-named file at midnight. File history is limited to 14 days and 300 MB per service. Docker Compose enables this by default and stores files in the named `logs-data` volume mounted at `/logs`; each image creates that directory as the non-root service user before Docker initializes the named volume from it. A named volume avoids host bind-mount UID/GID differences, and the shared volume holds separate filenames for each service. Docker console logs remain available through `docker compose logs` and are capped at 10 MB per file, with three files retained.

To disable file logging in Compose, set `SPRING_PROFILES_ACTIVE=` in `backend/.env`; console output remains enabled. To enable it locally, include `filelog` in `SPRING_PROFILES_ACTIVE` and set `APP_LOG_DIR` to a writable directory. All Java services use `Asia/Kolkata` as their JVM timezone for date-based log filenames and timestamps.

The default payment provider is a local test stub. It returns an intent and client secret but does not complete payment by itself. To use Stripe test mode, set `PAYMENT_PROVIDER=stripe`, `STRIPE_SECRET_KEY=sk_test_...`, and `STRIPE_WEBHOOK_SECRET=whsec_...`. Run `stripe listen --forward-to localhost:8080/api/payments/webhooks/stripe` and use the printed webhook signing secret. The client must confirm the returned PaymentIntent using Stripe.js or another Stripe test client; Stripe then sends the signed webhook. Card details are never sent to or stored by this backend.

## API quick start

The complete request set is in [backend/postman/e-commerce.postman_collection.json](backend/postman/e-commerce.postman_collection.json). Import it into Postman and use its collection variables. Requests go through the gateway at port 8080.

All services and the gateway return errors using the shared [OpenAPI error contract](backend/openapi/error-responses.yaml): timestamp, HTTP status, stable code, safe message, path, trace ID, and a `fieldErrors` array. Internal details for 5xx responses are logged with the trace ID and are not returned to clients.

Login and registration return a 15-minute access token in the response body and set a seven-day refresh token as an HttpOnly, SameSite=Strict cookie scoped to `/api/auth`. `AUTH_REFRESH_COOKIE_SECURE=true` enables Secure cookies for HTTPS deployments; it defaults off for local HTTP. Refresh requests use the cookie and must include `X-Requested-With: XMLHttpRequest`; each successful refresh rotates the token, and reuse revokes its token family. Logout revokes the current refresh token and clears the cookie. Set `AUTH_REFRESH_COOKIE_ENABLED=false` to temporarily restore the legacy body-token transport.

Order creation (`POST /api/orders`) and payment-intent creation (`POST /api/payments/internal/intents`) accept a UUID `Idempotency-Key` header. The default `IDEMPOTENCY_REQUIRED=false` accepts missing keys temporarily and logs a warning; set it to `true` to reject requests without a key. A repeated key with the same user, endpoint, and request replays the stored status and response without repeating side effects. Reusing the key with a different request returns 422 (`IDEMPOTENCY_KEY_REUSED`); a concurrent duplicate returns 409 with `Retry-After: 1`. Keys and response snapshots expire after 24 hours, with expired rows removed daily at 02:00 Asia/Kolkata. Stripe webhook event IDs are claimed atomically with payment updates so concurrent delivery is processed once.

The user and category list endpoints accept optional `page` (default `0`) and `size` (default `100`, maximum `100`) query parameters. Responses remain JSON arrays; request later pages by incrementing `page`. The admin sales report at `GET /api/sales` returns completed-order count and gross revenue in INR, plus a separate count of cancelled orders. Only `CONFIRMED`, `PACKED`, `SHIPPED`, and `DELIVERED` orders contribute to revenue.

The gateway applies a local fixed-window limit of 10 login requests and 20 checkout requests per minute per remote IP. This is intentionally local to the single gateway instance; deployments behind a reverse proxy must configure trusted client-address forwarding or move rate limiting to that trusted edge.

1. Run **Auth → Register buyer**. It creates a new buyer email and stores the access token. Normal registration creates `ROLE_USER`.
2. Set the Postman `adminEmail` and `adminPassword` variables to `ADMIN_EMAIL` and `ADMIN_PASSWORD` from `backend/.env`, then run **Auth → Login admin** to store the admin token.
3. Run **Catalog → Create category (admin)**, then **Catalog → Create product (admin)**. The catalog service creates its inventory stock row in the same database transaction.
4. Call **Inventory → Get stock (buyer)** to verify the stock record exists immediately.
5. Run **Cart → Add item** and **Orders → Create order**. The collection supplies a UUID `Idempotency-Key`; the optional **Replay create order** request reuses the key and body to verify the original response is replayed. Clear `orderIdempotencyKey` before creating a different order. Cart data is persisted in PostgreSQL. The client sends product IDs and quantities only. The backend looks up current prices from catalog-service and returns the order as `PENDING` while inventory reservation and payment work continue.
6. Poll **Orders → Get order**. With the Stripe test provider, confirm the payment intent in a payment client; the signed webhook drives the order to `CONFIRMED`. With the default stub, an intent is created but no success webhook is generated.
7. Admin can use **Orders → Update order status** for the supported progression `CONFIRMED → PACKED → SHIPPED → DELIVERED`. Order status changes trigger an asynchronous in-process development email log. Admin sales reports are available at `GET /api/sales`; cancelling an order restores its inventory reservation and refunds a succeeded payment.

The Postman collection also includes profile/address, cart, product search, order cancellation, payment lookup, sales reporting, notification capabilities, and health requests. Run requests manually in the workflow order above rather than running every collection item as one sequence: order cancellation and the admin shipment progression are alternative paths, and shipment requires a confirmed payment. Postman stores the HttpOnly refresh cookie in its cookie jar; the refresh request updates the access token variable without exposing the refresh token in JSON.

## Useful URLs

- Gateway health: `http://localhost:8080/actuator/health`
- Eureka and service endpoints are internal to the Compose network; only the gateway has a published port.
- Notification capability check: `GET http://localhost:8080/api/notifications/capabilities` (requires a bearer token through the gateway)

## Build and test without Docker

```sh
cd backend
./gradlew build
```

On Windows PowerShell:

```powershell
Set-Location backend
.\gradlew.bat build
```

Unit tests cover service logic. Kafka integration tests use embedded Kafka. Database Testcontainers tests require Docker; where a test is configured to skip without a Docker runtime, it will be reported as skipped. For local standalone service runs, start PostgreSQL, Kafka, and Eureka first, then run for example:

Springdoc/Swagger and the H2 fallback database are available to local `bootRun` development runs but are development-only dependencies, so they are excluded from executable production jars and runtime images. H2 remains on test runtime classpaths.

The Gradle build includes the six deployable Spring Boot services and the shared `event-contracts` module. Merged domains are built within `auth-service`, `catalog-service`, and `order-service`; the retired service modules are not included.

The catalog service is restored under `backend/catalog-service`. The order service includes the database-backed cart under `backend/order-service/cart`. The shared `common-logging` module supplies the optional Spring Boot Logback configuration used by all services.

```sh
cd backend
./gradlew :order-service:bootRun
```

`application.yml` defaults target local development infrastructure (`localhost` and H2 where configured). Compose overrides database, Kafka, and Eureka addresses for the container network.

## Run the frontend

The Angular storefront lives in `frontend/`. It uses standalone components, lazy routes, zoneless change detection, typed reactive forms, a 60-second product GET cache, and an in-memory access token. The development proxy forwards `/api` to the gateway at `http://localhost:8080`, so the browser calls the same origin and backend CORS settings are not needed for local development.

Start the backend separately using the Gradle or Compose commands above, then run:

```sh
cd frontend
npm install
npm start
```

Open `http://localhost:4200/`. The customer routes include the home page, catalog, product detail, sign-in, and registration. Account, cart, checkout, order, payment, notification, and admin routes are also present; screens that need backend endpoints that do not exist are labeled as phase 2 in the UI and source.

Create an optimized production build with `npm run build`; files are written to `frontend/dist/ecommerce-ui/browser`. Angular's production budgets cap the initial bundle at 320 KB raw, any emitted JavaScript file at 51 KB raw, and a component stylesheet at 8 KB warning / 12 KB error. A dependency-free post-build check also gzips the entry scripts and each lazy chunk, failing above 150 KB initial JavaScript or 50 KB for any lazy JavaScript chunk.

Build the small Nginx image from the repository root with:

```sh
docker build -t ecommerce-ui:local ./frontend
```

The container serves the SPA, enables gzip and hashed asset caching, and proxies `/api/` to the Compose service name `gateway-service:8080`. Run it on the same Docker network as the backend Compose stack for API access. The backend Compose file is unchanged.

## PostgreSQL backups and restore

Keep the Compose PostgreSQL service running, then create custom-format dumps of `Users`, `Catalog`, `Orders`, and `Payments`:

```sh
bash scripts/backup-postgres.sh
```

Backups are written to `backups/postgres/` with Asia/Kolkata timestamps and restricted file permissions. The script keeps the newest seven dumps per database and reads Compose credentials from `backend/.env`; it does not print credentials. Protect this directory as sensitive customer data and encrypt backups before copying them off-host.

Restore a dump only into a new, empty database name; the script refuses an existing target and never drops or overwrites a database:

```sh
bash scripts/restore-postgres.sh backups/postgres/Catalog-YYYYMMDD-HHMMSS.dump scratch_restore_catalog
```

Schedule a daily backup for 03:00 Asia/Kolkata by placing this in the crontab:

```cron
CRON_TZ=Asia/Kolkata
0 3 * * * cd /path/to/e_commerce_application && /bin/bash scripts/backup-postgres.sh >> /var/log/ecommerce-postgres-backup.log 2>&1
```

## Event flow

- Product creation initializes stock locally in the same database transaction.
- Order placement/edit records an order event in the order database's transactional outbox; inventory reservation and its result event are committed together in the catalog database.
- Payment intent creation and payment webhook status changes record their resulting events in the payment database's outbox. Order status changes and their events are committed together.
- Outbox publishers poll small batches every 1.5 seconds, publish to the existing topics with the aggregate key, retry failures with bounded exponential backoff, and retain published rows for three days. Delivery is at least once; consumers use event-ID deduplication and idempotent state transitions.
- A successful payment webhook results in `PaymentSucceeded`; order confirms, the local cart is cleared in the order transaction, and an asynchronous in-process listener logs the status notification.
- Order cancellation triggers payment cancellation/refund. Catalog currently does not consume `OrderCancelled` to release reserved inventory; this remains a known gap.
- Admin status updates publish `OrderStatusChanged` for external consumers; an in-process listener logs a development email addressed to the order owner.

Outbox publishers process at most 10 rows per batch and poll every 1.5 seconds by default. Kafka delivery is at least once; duplicate delivery is guarded by processed-event records and existing idempotent state checks. Failed sends use bounded exponential backoff, and published rows are deleted after three days. No new dependency or service container is required.
