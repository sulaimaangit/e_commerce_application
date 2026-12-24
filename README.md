# RigForge — e-commerce microservices

Java 21 / Spring Boot 4.0.7 Gradle multi-project e-commerce backend and Angular storefront for PC components and equipment (prices in INR). Services reach each other by fixed addresses (Compose service names locally), use an external PostgreSQL server with a separate database per data-owning service, and exchange Saga events through Kafka. Cart and payment data are stored in the `order` database. Use the API Gateway at `http://localhost:8080` for application requests.

## Repository layout

| Path | Contents |
| --- | --- |
| `backend/` | Gradle multi-project: the services, shared libraries (`common-logging`, `common-security`, `event-contracts`), `docker-compose.yml`, `.env.example` and the Postman collection in `backend/postman/` |
| `frontend/` | Angular storefront and admin app, its Dockerfile and Nginx config |
| `scripts/` | PostgreSQL backup, restore and migration helpers (`scripts/db/`) |
| `docs/` | `database.md` — database setup, migration, backups and AWS RDS |
| `.github/` | CI workflow |

This README and `docs/database.md` document the application setup, service operations, and database architecture.

## Services

The storefront and checkout target the Indian market: catalog and order amounts are in INR, the UI uses the `en-IN` locale, and displayed dates use India Standard Time (`Asia/Kolkata`). No currency conversion or tax calculation is applied.

| Service | Purpose | Container port | Compose host port |
| --- | --- | ---: | ---: |
| frontend | Angular SPA served by Nginx | 80 | 127.0.0.1:8000 |
| gateway-service | JWT validation, authorization, routing | 8080 | 127.0.0.1:8080 |
| auth-service | Registration, login, refresh, bootstrap admin, current-user lookup | 8081 | 127.0.0.1:8081 |
| catalog-service | Product, category, stock, and inventory reservations | 8082 | 127.0.0.1:8082 |
| order-service | Orders, PostgreSQL carts, sales, payments (stub or Stripe test mode, signed webhooks); notification route is a placeholder | 8083 | 127.0.0.1:8083 |
| PostgreSQL | Per-service databases | 5432 | External by default; optional Compose profile |
| Kafka | Saga event broker | 9092 | internal only |
| Mailpit | Catches the emails the app sends while developing | 1025 / 8025 | 127.0.0.1:8025 (inbox) |

The three service-owned PostgreSQL databases are exactly `auth`, `catalog`, and `order`; all three services use the shared login role `ecomm`. Services connect to a PostgreSQL 18 endpoint configured by environment variables. Flyway is the only application-schema mechanism; Hibernate schema updates are disabled. See [docs/database.md](docs/database.md) for pgAdmin setup, optional container mode, safe migration, backups, and AWS RDS.

## Requirements

- Docker Desktop (or Docker Engine) with Compose v2
- Java 21 and the Gradle wrapper for local builds
- Docker memory limits: 384 MiB per Java service, 64 MiB for the frontend, 64 MiB for Mailpit, and 512 MiB for Kafka. The optional PostgreSQL container has a 256 MiB limit.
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

The local PostgreSQL 18 server must be running and bootstrapped before the default Compose stack starts. Ports follow one scheme: 800x for the web tier (storefront 8000, Angular dev server 8001) and 808x for the API tier (gateway 8080, auth 8081, catalog 8082, order 8083). Every published port is bound to loopback, so only this machine can reach the stack; browsers go through the storefront, which proxies `/api` to the gateway. Containers reach the host database through `host.docker.internal`; Kafka remains on the Compose network. Service readiness checks include the database health indicator, and the gateway waits for healthy business services. Java services use layered Spring Boot jars in non-root JRE Alpine images. The optional `local-db-container` profile uses the retained `postgres-data` volume and initializes the lowercase databases only on a brand-new volume. It is not started by default. Check startup and consumer logs with:

Compose limits Java heap sizing to 50% of each container's memory limit. There is no service registry: the gateway routes to `AUTH_SERVICE_URL`, `CATALOG_SERVICE_URL` and `ORDER_SERVICE_URL` (Compose sets them to the service names), and order-service reads catalog prices from `CATALOG_SERVICE_URL`. On AWS, point these at ECS service-discovery names or internal load balancers.

```sh
docker compose logs -f gateway-service auth-service catalog-service order-service
```

Stop the application containers. This does not affect the external PostgreSQL data:

```sh
docker compose down
```

Do not use `docker compose down -v`: the optional `postgres-data` volume may contain legacy source data used for migration.

## Development configuration

Compose configuration is read from the ignored `backend/.env`. Copy `backend/.env.example` to that path, replace every placeholder, then set the shared database-role password from that file in pgAdmin or interactively with `psql`'s `\password` command. The bootstrap SQL contains no passwords. For AWS, use `backend/.env.aws.example` as a variable template and inject actual credentials from Secrets Manager or SSM rather than saving them in a file. The database variables are documented in [docs/database.md](docs/database.md). Generate your own JWT signing key with `openssl rand -base64 48`: whoever knows it can sign in as an administrator, so the services refuse to start without one, with one shorter than 48 bytes, or with one that was ever published in this repository. The bootstrap-admin password needs at least 8 characters with a letter and a number (12 with the `prod` profile):

```dotenv
DB_HOST=host.docker.internal
DB_PORT=5432
DB_SSL_MODE=disable
APP_DB_USERNAME=ecomm
APP_DB_PASSWORD=<strong-shared-database-password>
AUTH_DB_NAME=auth
CATALOG_DB_NAME=catalog
ORDER_DB_NAME=order
JWT_SECRET=<output of: openssl rand -base64 48>
JWT_EXPIRATION_MS=900000
JWT_REFRESH_EXPIRATION_MS=604800000
AUTH_REFRESH_COOKIE_ENABLED=true
AUTH_REFRESH_COOKIE_SECURE=false
ADMIN_EMAIL=admin@example.com
ADMIN_PASSWORD=<strong-admin-password>
SPRING_PROFILES_ACTIVE=filelog
APP_LOG_DIR=/logs
CORS_ORIGINS=http://localhost:8000,http://localhost:8001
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

### Paying for an order

After an order is placed and its items are reserved, the order confirmation page shows a **Pay** box (also reachable from the order page's **Pay now** button and at `/payment/result/{orderId}`). What it shows depends on `PAYMENT_PROVIDER`:

- **`stub`** (default): no real provider. The box has a **Simulate successful payment** button, which calls `POST /api/payments/orders/{orderId}/simulate-success`. That endpoint exists only with the stub (it answers `404` with Stripe), only works for the order's owner, and drives the order to `CONFIRMED` through the normal `PaymentSucceeded` event.
- **`stripe`** (test mode): the box is Stripe's Payment Element, loaded from `js.stripe.com`. Card details go straight from the browser to Stripe and never reach this backend. Set `STRIPE_SECRET_KEY=sk_test_...`, `STRIPE_PUBLISHABLE_KEY=pk_test_...` and `STRIPE_WEBHOOK_SECRET=whsec_...` (order-service refuses to start without both test keys), then run `stripe listen --forward-to localhost:8080/api/payments/webhooks/stripe` and use the signing secret it prints. Pay with test card `4242 4242 4242 4242`, any future expiry date and any CVC; `4000 0000 0000 0002` is declined. Stripe's signed `payment_intent.succeeded` webhook confirms the order. Without `stripe listen` (or a webhook endpoint in the Stripe dashboard), payments succeed at Stripe but orders stay `PENDING`.

The storefront reads the provider and publishable key from `GET /api/payments/config` (signed in), so switching providers needs only an order-service restart. A **declined** attempt (`payment_intent.payment_failed`) no longer cancels the order: the PaymentIntent stays open and the customer can try another card. An unpaid order stays `PENDING` with its stock reserved until it is paid or cancelled. Cash-on-delivery orders get no pay box; they also stay `PENDING`, because nothing confirms them yet.

## Sign in with Google

Customers can sign in or register with **Continue with Google** on the login and register pages. The browser gets a Google ID token; our own auth-service verifies it on the server (Google's signing keys, our client id as audience, Google as issuer, not expired, and a **verified** email) and then issues the same access token and refresh cookie as a password login. Only the public **client id** is used: there is no client secret anywhere.

Rules the backend enforces:

- A new Google user is always an ordinary customer (`ROLE_USER`). Google can never create or enter an administrator account: an admin must sign in with their password.
- If a password account with the same **verified** email already exists, Google is linked to it instead of creating a duplicate.
- A Google-only account (no password yet) that tries the password form is told to use Google or set a password in its account settings.
- Deactivated accounts cannot sign in either way.

### Create the OAuth client (once per environment)

1. Open [Google Cloud Console](https://console.cloud.google.com/) and pick or create a project.
2. **APIs & Services → OAuth consent screen**: choose *External*, fill in the app name (RigForge) and your support email, and add the scopes `openid`, `email` and `profile` (these are the defaults). While the app is in *Testing*, add your Google accounts under *Test users*.
3. **APIs & Services → Credentials → Create credentials → OAuth client ID**, application type **Web application**.
4. Under **Authorised JavaScript origins** add `http://localhost:8000` (and `http://localhost:8001` if you use the dev server) for local use, and later your production origin, for example `https://shop.your-domain.example`. No redirect URIs are needed.
5. Copy the **Client ID** (it ends in `.apps.googleusercontent.com`) into `backend/.env` as `GOOGLE_CLIENT_ID=...` and restart the stack: `docker compose up -d auth-service`.

The frontend learns the client id from `GET /api/auth/config`, so nothing needs rebuilding. If `GOOGLE_CLIENT_ID` is empty the button is simply not shown. Never commit real values: `.env` is git-ignored, and `.env.example` only documents the variable.

## Accounts

Signed-in customers manage their account at `/user/account`: **Profile** (name, Indian mobile number stored as `+91XXXXXXXXXX`, optional https profile picture), **Email**, **Password**, saved **Addresses** and a **Danger zone** to deactivate the account. Administrators manage accounts at `/admin/users` (search, role/status/sign-in filters, user detail with saved addresses and an audit trail).

| Endpoint | Who | Notes |
|---|---|---|
| `GET` / `PATCH /api/users/me` | signed in | `PATCH` sends the `version` it loaded; a concurrent edit returns `409` |
| `POST /api/users/me/email` | password accounts | `{newEmail, currentPassword}` → `202`. Sends a confirmation link to the **new** address (and a heads-up to the old one); the email changes only when the link is clicked. See [Email](#email-verification-password-reset-and-mail) |
| `POST /api/users/me/password` | signed in | 8–72 characters with a letter and a digit, different from the current one. A Google-only account sets its first password without `currentPassword`. Other sessions are revoked, this one stays |
| `GET /api/users/states` | signed in | the fixed list of states and union territories used by the address forms |
| `GET` / `POST /api/users/me/addresses`, `PUT` / `DELETE …/{id}`, `POST …/{id}/default` | signed in | up to 10 per account, exactly one default, the PIN code is six digits not starting with 0; another user's id is a `404` |
| `DELETE /api/users/me` | signed in | soft delete (`DEACTIVATED`); password for password accounts, typed email for Google-only accounts; orders and payments stay |
| `GET /api/users`, `GET` / `PATCH /api/users/{id}`, `POST …/{id}/activate`, `…/deactivate` | `ROLE_ADMIN` | admins can correct name and phone and switch an account on or off, but cannot change roles, emails or passwords, deactivate themselves, or deactivate the last active administrator. Every change is written to an audit trail |

Things to know:

- The password, refresh tokens and the Google subject are never returned by any endpoint.
- Access tokens carry a session id so "sign out my other devices" can keep the current one. A deactivated user's access token stays valid on the other services for up to 15 minutes (its lifetime); auth-service itself refuses it at once.
- Orders, carts and payments are keyed by email, so after an **email change** earlier orders stay linked to the old address. That address stays reserved for the account that had it (table `released_email`): nobody else can register it and see those orders. The change itself needs the confirmation link sent to the new address, and ends every session (the access tokens carry the old email).
- The bootstrap administrator (`ADMIN_EMAIL`) cannot change its email or deactivate itself, because the next restart would create it again.
- Checkout lists the saved addresses with the default preselected, and can save a newly typed one. The order keeps its own copy (a snapshot) of the address, and order-service never calls auth-service.

## Email: verification, password reset and mail delivery

Accounts must prove they own their email address before they can **place orders**. Unverified users can still browse, fill a cart and edit their profile. The rule is enforced by order-service from a signed `emailVerified` claim in the access token, not only by the UI: `POST /api/orders` answers `403` with code `EMAIL_NOT_VERIFIED`. Every account that existed before this feature (and the bootstrap administrator) was marked verified by the migration; Google sign-in (currently disabled) creates verified accounts, because Google's `email_verified` is trusted.

| What | Endpoint | Notes |
|---|---|---|
| Verify | `POST /api/auth/verify-email` `{token}` | public; the link is `APP_BASE_URL/auth/verify-email?token=…`, valid 24 h, single use |
| Resend verification | `POST /api/auth/resend-verification` | signed in; at most 1 per 60 s and 5 per day per user, `429` with `Retry-After` beyond that |
| Forgot password | `POST /api/auth/forgot-password` `{email}` | **always `200` with the same body** whether or not the address has an account; link valid 30 min, single use; per-account limit of 3 mails an hour (extra requests are silently skipped) |
| Reset password | `POST /api/auth/reset-password` `{token,newPassword}` | same password rules as everywhere; revokes **every** refresh-token family, sends a "password changed" notice, and counts as proof of the inbox (the address becomes verified) |
| Change email | `POST /api/users/me/email` then `POST /api/auth/confirm-email-change` `{token}` | the link goes to the **new** address, a notice to the old one; the old address keeps working until the link is clicked, which signs the user out everywhere |

Tokens are 32 random bytes (URL-safe base64). **Only the SHA-256 hash is stored** (`email_token` table), a token is redeemed with one atomic `UPDATE` so two simultaneous clicks cannot both succeed, and an unknown, expired, used or wrong-purpose token all give the same `400 INVALID_TOKEN`. A nightly job (03:30 Asia/Kolkata) deletes tokens that expired or were used more than 7 days ago. The gateway adds a per-IP limit on top (5 requests a minute for the endpoints that send mail).

Addresses are trimmed and lower-cased, must look like an email address, are at most 254 characters, are unique ignoring case, and are refused when they belong to a disposable-mail domain (`app.auth.disposable-domains`, a comma-separated list with a small default; set it empty to turn the check off). Signing in or asking for a password reset is never blocked because of the domain.

### See the emails locally (Mailpit)

`docker compose up` starts [Mailpit](https://mailpit.axllent.org/), a fake mail server. Everything the app sends is caught there and **nothing leaves your machine**. Open the inbox at **http://127.0.0.1:8025**, register a new account, and click the link in the "Verify your email for RigForge" message. The inbox is only reachable from this computer.

### Configuration

All of it is environment variables for auth-service (see `backend/.env.example`; no real secret belongs in a committed file):

| Variable | Default | Meaning |
|---|---|---|
| `APP_BASE_URL` | `http://localhost:8000` | public address of the site; links in emails point here |
| `MAIL_PROVIDER` | `smtp` | `smtp` or `ses` |
| `MAIL_FROM` | `RigForge <no-reply@rigforge.local>` | the From header (for SES it must be a verified identity) |
| `SMTP_HOST` / `SMTP_PORT` | `mailpit` / `1025` | the SMTP server |
| `SMTP_USERNAME` / `SMTP_PASSWORD` | empty | only if the server needs a login |
| `SMTP_STARTTLS` | `false` | turn on for a real relay |
| `AWS_REGION` | empty | the SES region (`MAIL_PROVIDER=ses`) |

Mail is sent in the background after the database transaction commits, with up to three attempts, so a mail outage can never make registration or a reset request fail. Failures are logged with the kind of mail, the user id and a trace id; **tokens, links and addresses are never logged**.

### Switching to Amazon SES on AWS

1. In the SES console (in your chosen region) **verify your sending domain** (add the DKIM and SPF records it shows to your DNS), and optionally a custom MAIL FROM domain.
2. **Request production access.** New SES accounts are in the sandbox and can only send to verified addresses until AWS grants it.
3. Give the auth-service's runtime an **IAM role** that allows `ses:SendEmail` (and `ses:SendRawEmail`) on your identity. The AWS SDK finds its credentials through the default provider chain (task or instance role, environment, or profile): there is no access key to configure or commit.
4. Set `MAIL_PROVIDER=ses`, `AWS_REGION=<region>`, `MAIL_FROM="RigForge <no-reply@your-domain>"` and `APP_BASE_URL=https://your-domain`, then restart only auth-service. `backend/.env.aws.example` has these as placeholders.

## API quick start

The complete request set is in [backend/postman/e-commerce.postman_collection.json](backend/postman/e-commerce.postman_collection.json). Import it into Postman and use its collection variables. Requests go through the gateway at port 8080.

All services and the gateway return errors using one shared error contract: `timestamp`, HTTP `status`, stable `code`, safe `message`, `path`, `traceId`, and a `fieldErrors` array of `{field, message}`. Internal details for 5xx responses are logged with the trace ID and are not returned to clients.

Login and registration return a 15-minute access token in the response body and set a seven-day refresh token as an HttpOnly, SameSite=Strict cookie scoped to `/api/auth`. `AUTH_REFRESH_COOKIE_SECURE=true` enables Secure cookies for HTTPS deployments; it defaults off for local HTTP. Refresh requests use the cookie and must include `X-Requested-With: XMLHttpRequest`; each successful refresh rotates the token, and reuse revokes its token family. Logout revokes the current refresh token and clears the cookie. Set `AUTH_REFRESH_COOKIE_ENABLED=false` to temporarily restore the legacy body-token transport.

Order creation (`POST /api/orders`) and payment-intent creation (`POST /api/payments/internal/intents`) accept a UUID `Idempotency-Key` header. The default `IDEMPOTENCY_REQUIRED=false` accepts missing keys temporarily and logs a warning; set it to `true` to reject requests without a key. A repeated key with the same user, endpoint, and request replays the stored status and response without repeating side effects. Reusing the key with a different request returns 422 (`IDEMPOTENCY_KEY_REUSED`); a concurrent duplicate returns 409 with `Retry-After: 1`. Keys and response snapshots expire after 24 hours, with expired rows removed daily at 02:00 Asia/Kolkata. Stripe webhook event IDs are claimed atomically with payment updates so concurrent delivery is processed once.

The user and category list endpoints accept optional `page` (default `0`) and `size` (default `100`, maximum `100`) query parameters. Responses remain JSON arrays; request later pages by incrementing `page`. The admin sales report at `GET /api/sales` returns completed-order count and gross revenue in INR, plus a separate count of cancelled orders. Only `CONFIRMED`, `PACKED`, `SHIPPED`, and `DELIVERED` orders contribute to revenue.

The gateway applies an in-memory sliding-window limit per client address (`app.rate-limit.*`): 15 requests a minute to the sensitive endpoints (sign-in: login, register, Google and redeeming emailed links; account secrets: password change, email change and account deactivation), **5 a minute to the endpoints that send mail** (forgot password, resend verification) and 20 a minute to placing or editing orders, and 120 a minute to refresh and logout. Over the limit the gateway answers `429` with `Retry-After` in the shared error format. The counters live in the gateway process, so they are per instance. How the client address is determined, and what to set when another proxy is in front, is described under [Security](#security).

1. Run **Auth → Register buyer**. It creates a new buyer email and stores the access token. Normal registration creates `ROLE_USER`.
2. Set the Postman `adminEmail` and `adminPassword` variables to `ADMIN_EMAIL` and `ADMIN_PASSWORD` from `backend/.env`, then run **Auth → Login admin** to store the admin token.
3. Run **Catalog → Create category (admin)**, then **Catalog → Create product (admin)**. The catalog service creates its inventory stock row in the same database transaction.
4. Call **Inventory → Get stock (buyer)** to verify the stock record exists immediately.
5. Run **Cart → Add item** and **Orders → Create order**. The collection supplies a UUID `Idempotency-Key`; the optional **Replay create order** request reuses the key and body to verify the original response is replayed. Clear `orderIdempotencyKey` before creating a different order. Cart data is persisted in PostgreSQL. The client sends product IDs and quantities only. The backend looks up current prices from catalog-service and returns the order as `PENDING` while inventory reservation and payment work continue.
6. Poll **Orders → Get order**. With the Stripe test provider, confirm the payment intent in a payment client; the signed webhook drives the order to `CONFIRMED`. With the default stub, an intent is created but no success webhook is generated.
7. Admin can use **Orders → Update order status** for the supported progression `CONFIRMED → PACKED → SHIPPED → DELIVERED`. Order status changes trigger an asynchronous in-process development email log. Admin sales reports are available at `GET /api/sales`; cancelling an order restores its inventory reservation and refunds a succeeded payment.

The Postman collection also contains requests for the account (profile, email, password, saved addresses, deactivation), admin user management, cart, product search, order cancellation, payment lookup, sales reporting, notification capabilities, and health. Notification requests are placeholders for an API that is not implemented. Run requests manually in the workflow order above rather than running every collection item as one sequence: order cancellation and the admin shipment progression are alternative paths, and shipment requires a confirmed payment. Postman stores the HttpOnly refresh cookie in its cookie jar; the refresh request updates the access token variable without exposing the refresh token in JSON.

## Security

| Threat | What stops it |
| --- | --- |
| SQL injection | Every query binds its values as parameters; sort orders are picked from a fixed list. Tests send injection strings to search, sort, id, sign-in and registration inputs |
| Forged tokens | Tokens are signed with HS384 and nothing else is accepted. `common-security` refuses to start a service with a missing, short or published `JWT_SECRET`. To revoke every session at once, change the key and restart |
| Password guessing | Two limits: 15 sign-in requests a minute per address at the gateway, and in auth-service 10 failed attempts per 15 minutes per address and account, 50 per account overall (`app.auth.password-attempts.*`). Sign-in takes equally long whether or not the account exists |
| Faked client addresses | nginx replaces `X-Forwarded-For` with the connection's address; the gateway reads only the entry its own proxy wrote and passes it on as `X-Client-Ip`, which it never accepts from outside. IPv6 clients are counted per /64 network |
| Account takeover | A password reset or change ends other sessions and cancels a pending email change. An address someone gave up cannot be registered by others. When Google proves who owns an address, an unverified account under it loses its password, sessions and addresses |
| Cross-site scripting | Angular escapes output, the Content-Security-Policy allows only our own scripts (and Stripe and Google), the refresh token is in an HttpOnly cookie, and image links must be http(s) |
| Cross-site request forgery | The refresh cookie is SameSite=Strict and needs a custom header; everything else uses a bearer token |
| Hoarding and flooding | 50 products per order and cart, 100 of each, 10 open unpaid orders per customer (`ORDERS_MAX_OPEN_UNPAID`), 20 order requests a minute, and 50 requests a second per address at nginx |
| Simultaneous changes | Orders and payments carry a version, so an edit cannot slip in while its payment arrives; the loser gets `409` |
| Vulnerable libraries | CI runs `npm audit`; Dependabot proposes updates weekly and the small ones merge themselves once CI passes. See [Library updates](#library-updates) |

Containers run without Linux capabilities (nginx keeps the four it needs) and cannot gain privileges. nginx logs request paths without their query, because links in emails carry single-use tokens.

**Behind another proxy.** By default the storefront container believes nobody about the client's address. When a TLS proxy or load balancer is in front, set `TRUSTED_PROXIES` to its address or network (space separated) as the container sees it; for a proxy on the same machine that is the gateway address of the Docker network (`docker network inspect e-commerce_default`).

**Known limits.** Registration says when an email is already registered. The limits are counted in memory, so they are per instance and reset on restart. The three databases share one login role.

## Library updates

Dependabot (`.github/dependabot.yml`) opens pull requests against `main` every week, and CI (`.github/workflows/ci.yml`) decides what happens to them:

| Update | What happens |
| --- | --- |
| Backend and frontend libraries, patch and minor versions | Merged automatically once the build and all tests pass. `main` is then tested again; if that fails, an issue is opened |
| Any update whose tests fail | Stays open for you |
| Major versions, Docker images, GitHub Actions | Stay open for you, with the test result shown. CI does not build the Docker images, so build and start them locally before merging an image update |
| Major versions of Java, Node, PostgreSQL and TypeScript | Not proposed: each needs planned work (a toolchain change, a database migration, support in Angular) |

New versions are proposed only after they have been public for a week, because malicious or broken releases are usually noticed within days. Security updates skip that wait; they need "Dependabot security updates" switched on in the repository settings.

`main` can therefore move without you. Before continuing on another branch, run `git pull origin main`. To pause the automation, delete the `merge-update` job.

## Useful URLs

- Gateway health: `http://localhost:8080/actuator/health`
- Storefront: `http://localhost:8000`; catalog API through Nginx: `http://localhost:8000/api/products`
- Backend diagnostic ports (auth 8081, catalog 8082, order 8083) are bound to loopback
- The gateway declares `/api/notifications/**`, but the order service does not currently implement a notification controller; its Postman capability request is a placeholder.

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

Unit tests cover service logic. Kafka integration tests use embedded Kafka. Database Testcontainers tests require Docker; where a test is configured to skip without a Docker runtime, it will be reported as skipped. For local standalone service runs, start PostgreSQL and Kafka first, then run for example:

Springdoc/Swagger and the H2 fallback database are available to local `bootRun` development runs but are development-only dependencies, so they are excluded from executable production jars and runtime images. H2 remains on test runtime classpaths.

The Gradle build includes the four deployable Spring Boot services (gateway, auth, catalog, order) and the shared `event-contracts`, `common-logging` and `common-security` modules. Merged domains are built within `auth-service`, `catalog-service`, and `order-service` (cart and payments live in order-service); the retired service modules, including the former payment-service and Eureka registry, are not included.

The catalog service is restored under `backend/catalog-service`. The order service includes the database-backed cart under `backend/order-service/cart`. The shared `common-logging` module supplies the optional Spring Boot Logback configuration used by all services.

```sh
cd backend
export JWT_SECRET="$(openssl rand -base64 48)"   # required, and the same value for every service you run
./gradlew :order-service:bootRun
```

`application.yml` defaults target local development infrastructure (`localhost` and H2 where configured). Compose overrides database, Kafka, and service addresses for the container network.

## Run the frontend

The Angular storefront lives in `frontend/`. It uses standalone components, lazy routes, zoneless change detection, typed reactive forms, a 60-second product GET cache, and an in-memory access token. The development proxy forwards `/api` to the gateway at `http://localhost:8080`, so the browser calls the same origin and backend CORS settings are not needed for local development.

Start the backend separately using the Gradle or Compose commands above, then run:

```sh
cd frontend
npm install
npm start
```

Open `http://localhost:8001/` (dev server) or `http://localhost:8000/` (Docker storefront). The customer routes include the home page, catalog, product detail, sign-in, and registration. Account, cart, checkout, order, payment, notification, and admin routes are also present; screens that need backend endpoints that do not exist are labeled as phase 2 in the UI and source.

Create an optimized production build with `npm run build`; files are written to `frontend/dist/ecommerce-ui/browser`. Angular's production budgets cap the initial bundle at 320 KB raw, any emitted JavaScript file at 51 KB raw, and a component stylesheet at 8 KB warning / 12 KB error. A dependency-free post-build check also gzips the entry scripts and each lazy chunk, failing above 150 KB initial JavaScript or 50 KB for any lazy JavaScript chunk.

Build the small Nginx image from the repository root with:

```sh
docker build -t ecommerce-ui:local ./frontend
```

The container serves the SPA, enables gzip and hashed asset caching, and proxies `/api/` to the Compose service name `gateway-service:8080`. The frontend is included in `backend/docker-compose.yml`; the normal `docker compose up --build -d` command builds and starts it with the backend stack.

### Moving existing payments (one time)

Payments used to live in a separate payment-service with its own `payment` database. They now live in order-service, in the `order` database (migration `V9__payments.sql`). On a database that already had payments, copy them once after the merged order-service has started:

```sh
bash scripts/db/merge-payment-into-order.sh
```

It copies payments, webhook records, processed-event markers, unexpired idempotency keys and any unpublished outbox events, refuses to run twice, and leaves the old `payment` database untouched so you can drop it when satisfied. New installations need nothing: the bootstrap scripts no longer create a `payment` database.

## Production deploy checklist

Work through this list before the store takes real orders. Nothing here is optional.

**Payments**

- [ ] **Replace the stub payment provider.** `PAYMENT_PROVIDER=stub` marks orders paid without charging anyone. Set `PAYMENT_PROVIDER=stripe` with live `STRIPE_SECRET_KEY`, `STRIPE_PUBLISHABLE_KEY` and `STRIPE_WEBHOOK_SECRET`, and point the Stripe webhook at `https://<your-domain>/api/payments/webhooks/stripe`. The `prod` profile refuses to start with the stub unless `ALLOW_STUB_PAYMENTS=true`, which is only for a staging stack.
- [ ] Make a real test purchase and a refund with live keys before announcing the store.

**Profile and secrets**

- [ ] Run every service with `SPRING_PROFILES_ACTIVE=prod` (add `,aws` on AWS for the smaller connection pools). The profile has no development fallbacks: a missing value stops startup.
- [ ] Generate a new `JWT_SECRET` (`openssl rand -base64 48`), the same value for the gateway and all three services. Never reuse the development value.
- [ ] Set strong, unique `APP_DB_PASSWORD` and `ADMIN_PASSWORD`. Keep secrets in a secret store (for example AWS Secrets Manager or SSM Parameter Store), never in the image or the repository. `backend/.env` stays git-ignored.
- [ ] Set `APP_BASE_URL` to the public `https://` address (links in emails use it).

**HTTPS, cookies and CORS**

- [ ] Serve the site only over HTTPS (a load balancer or CDN in front of nginx). The HSTS header nginx sends only takes effect over HTTPS.
- [ ] Keep `AUTH_REFRESH_COOKIE_SECURE=true` (the `prod` default) so the refresh cookie is never sent over plain HTTP.
- [ ] If a TLS proxy or load balancer stands in front of the storefront container, set `TRUSTED_PROXIES` to its address as the container sees it. Without it every visitor appears to come from the proxy and they all share one rate limit. Never set it to a range that visitors can be in. See [Security](#security).
- [ ] Set `CORS_ORIGINS` to the public site address only, for example `https://www.example.in`.
- [ ] Publish only the storefront (nginx). Do not expose the gateway, services, Kafka, Postgres or Mailpit to the internet.

**Email**

- [ ] Switch `MAIL_PROVIDER` to `ses` (or a real SMTP server) with a verified sending domain, and set `MAIL_FROM` to that domain. Mailpit is only for development.

**Data and operations**

- [ ] Use a managed PostgreSQL with automated backups and test a restore (see the next section). Flyway runs migrations on startup, so take a backup before each release.
- [ ] Watch the `/actuator/health` checks from the load balancer; in `prod` they show only `UP` or `DOWN`, with no details.
- [ ] Decide on log retention and where logs go (for example CloudWatch).
- [ ] The login and registration rate limiter keeps its counts in each gateway's memory. Run one gateway, or move the limits to a shared store (Redis or the load balancer's WAF) before running several.

**Store content**

- [ ] Replace every `[bracketed]` placeholder on the Contact, Shipping, Returns, Privacy and Terms pages (`frontend/src/app/features/info/info-content.ts`) with real details, and have the policies legally reviewed.
- [ ] Add real products with images, specifications and stock, and remove test data.
- [ ] Sign in with Google stays off until `GOOGLE_CLIENT_ID` is set for the production origin.

## Starter product catalogue

`scripts/seed/rigforge-products.json` holds a starter catalogue: 118 real products across every category and
brand, with key specs and approximate Indian prices (INR, from 2026 retail listings, rounded). It has no images
(add your own photos in the admin) and every product gets placeholder stock of 20. Check the prices before you sell:
they are a starting point, not live quotes.

Load it into a running stack through the admin API (validation and inventory records apply as usual). Categories,
subcategories and brands must already exist; products whose exact name is already in the shop are skipped, so it
is safe to run again:

```bash
node scripts/seed/load-products.mjs --env backend/.env --dry-run   # show what would be created
node scripts/seed/load-products.mjs --env backend/.env             # create them
# another server: ADMIN_EMAIL=... ADMIN_PASSWORD=... node scripts/seed/load-products.mjs --site https://your-domain
```

## PostgreSQL backups and restore

Install PostgreSQL client tools on the host. The scripts use `TARGET_DB_HOST`, `DB_PORT`, `DB_SSL_MODE`, and the corresponding service username/password values from the environment or ignored `backend/.env`. They back up only the exact databases `auth`, `catalog`, and `order`:

```sh
bash scripts/backup-postgres.sh
```

Backups are written to `backups/postgres/` with Asia/Kolkata timestamps and restricted file permissions. The script keeps the newest seven dumps per database and does not print credentials. Protect this directory as sensitive customer data and encrypt backups before copying them off-host.

Restore only into the corresponding empty service database; the script refuses non-empty targets and never creates, drops, or overwrites a database:

```sh
bash scripts/restore-postgres.sh backups/postgres/catalog-YYYYMMDD-HHMMSS.dump catalog
```

Schedule a daily backup for 03:00 Asia/Kolkata by placing this in the crontab:

```cron
CRON_TZ=Asia/Kolkata
0 3 * * * cd /path/to/e_commerce_application && /bin/bash scripts/backup-postgres.sh >> /var/log/ecommerce-postgres-backup.log 2>&1
```

## Event flow

- Product creation initializes stock locally in the same database transaction.
- Order placement/edit records an order event in the order database's transactional outbox; inventory reservation and its result event are committed together in the catalog database.
- Payment intent creation and payment webhook status changes record their resulting events in the order database's outbox (payments live in order-service). Order status changes and their events are committed together.
- Outbox publishers poll small batches every 1.5 seconds, publish to the existing topics with the aggregate key, retry failures with bounded exponential backoff, and retain published rows for three days. Delivery is at least once; consumers use event-ID deduplication and idempotent state transitions.
- A successful payment webhook results in `PaymentSucceeded`; order confirms, the local cart is cleared in the order transaction, and an asynchronous in-process listener logs the status notification.
- Order cancellation triggers payment cancellation/refund and catalog consumes `OrderCancelled` to release reserved inventory.
- Admin status updates publish `OrderStatusChanged` for external consumers; an in-process listener logs a development email addressed to the order owner.

Outbox publishers process at most 10 rows per batch and poll every 1.5 seconds by default. Kafka delivery is at least once; duplicate delivery is guarded by processed-event records and existing idempotent state checks. Failed sends use bounded exponential backoff, and published rows are deleted after three days. No new dependency or service container is required.
