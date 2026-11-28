# E-commerce microservices

Java 21 / Spring Boot 4.0.7 Gradle multi-project e-commerce backend. Services register with Eureka, use a shared development PostgreSQL server with a separate database per data-owning service, and exchange Saga events through Kafka. Redis stores carts. Use the API Gateway at `http://localhost:8080` for application requests.

## Services

| Service | Purpose | Local port | Compose host port |
| --- | --- | ---: | ---: |
| registry-service | Eureka registry | 8761 | 8761 |
| gateway-service | JWT validation, authorization, routing | 8080 | 8080 |
| auth-service | Registration, login, refresh, bootstrap admin | 8083 | 18080 |
| product-service | Product and category catalog | 8081 | 18081 |
| sales-service | Existing sales module | 8082 | 18082 |
| user-service | Customer profiles and addresses | 8084 | 18083 |
| cart-service | Redis-backed cart | 8085 | 18084 |
| inventory-service | Stock and reservations | 8086 | 18086 |
| order-service | Orders and order status | 8087 | 18087 |
| payment-service | Test payment intents and signed webhooks | 8088 | 18088 |
| notification-service | Event consumer; logs development email | 8089 | 18089 |
| PostgreSQL | Per-service databases | 5432 | internal only |
| Redis | Cart store | 6379 | 6379 |
| Kafka | Saga event broker | 9092 | 29092 (host clients) |

Database names are `Users`, `Products`, `CustomerProfiles`, `Inventory`, `Orders`, `Payments`, and `Sales`. PostgreSQL is one container for local development; services connect to separate databases and do not share tables. The old `user-service` module is customer profile/address management; authentication is in `auth-service`.

## Requirements

- Docker Desktop (or Docker Engine) with Compose v2
- Java 21 and the Gradle wrapper for local builds
- At least 5 GB of free memory for building and running the complete stack
- Optional: Stripe CLI and Stripe test credentials for real test-mode payment confirmation

## Start the full stack

From the repository root:

```sh
docker compose config --quiet
docker compose up --build -d
docker compose ps
```

The first build downloads Gradle and container dependencies and can take a few minutes. PostgreSQL creates the service databases on its first start. Services then run Flyway migrations where configured. Check startup and consumer logs with:

```sh
docker compose logs -f gateway-service auth-service product-service inventory-service order-service payment-service notification-service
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

Compose defaults are for local development only. Before exposing the stack, set strong secrets and passwords in the shell or a root `.env` file (do not commit secrets):

```dotenv
JWT_SECRET=<base64-encoded-secret-of-at-least-32-bytes>
ADMIN_EMAIL=admin@example.com
ADMIN_PASSWORD=<password-of-at-least-8-characters>
PAYMENT_PROVIDER=stub
STRIPE_SECRET_KEY=
STRIPE_WEBHOOK_SECRET=
```

The default bootstrap admin is `admin@example.com` / `admin12345`. Change it before use outside a disposable local environment. Normal registration creates a `ROLE_USER`; it cannot create an admin.

The default payment provider is a local test stub. It returns an intent and client secret but does not complete payment by itself. To use Stripe test mode, set `PAYMENT_PROVIDER=stripe`, `STRIPE_SECRET_KEY=sk_test_...`, and `STRIPE_WEBHOOK_SECRET=whsec_...`. Run `stripe listen --forward-to localhost:8080/api/payments/webhooks/stripe` and use the printed webhook signing secret. The client must confirm the returned PaymentIntent using Stripe.js or another Stripe test client; Stripe then sends the signed webhook. Card details are never sent to or stored by this backend.

## API quick start

The complete request set is in [postman/e-commerce.postman_collection.json](postman/e-commerce.postman_collection.json). Import it into Postman and use its collection variables. Requests go through the gateway at port 8080.

1. Run **Auth → Register buyer**. It creates a new buyer email and stores the access token. Normal registration creates `ROLE_USER`.
2. Run **Auth → Login admin** to store the admin token. The values match the Compose defaults unless overridden.
3. Run **Catalog → Create product (admin)**. This publishes `ProductCreated`; inventory creates stock asynchronously.
4. Wait briefly, then call **Inventory → Get stock (buyer)** to verify the stock record exists.
5. Run **Cart → Add item** and **Orders → Create order**. The client sends product IDs and quantities only. The backend looks up current prices from product-service and returns the order as `PENDING` while inventory and payment work continue.
6. Poll **Orders → Get order**. With the Stripe test provider, confirm the payment intent in a payment client; the signed webhook drives the order to `CONFIRMED`. With the default stub, an intent is created but no success webhook is generated.
7. Admin can use **Orders → Update order status** for the supported progression `CONFIRMED → PACKED → SHIPPED → DELIVERED`. The notification-service logs the customer notification.

The Postman collection also includes profile/address, cart, product search, order cancellation, payment lookup, notification capabilities, and health requests. Run requests manually in the workflow order above rather than running every collection item as one sequence: order cancellation and the admin shipment progression are alternative paths, and shipment requires a confirmed payment. The refresh token is stored after registration/login; the refresh request returns a new pair.

## Useful URLs

- Gateway health: `http://localhost:8080/actuator/health`
- Eureka dashboard: `http://localhost:8761`
- Gateway OpenAPI routes: each service provides `/v3/api-docs` and `/swagger-ui/index.html` on its mapped host port, for example `http://localhost:18081/swagger-ui/index.html` for product-service.
- Notification capability check: `GET http://localhost:8080/api/notifications/capabilities` (requires a bearer token through the gateway)
- Auth direct port: `http://localhost:18080`; gateway routes are recommended for normal use.

## Build and test without Docker

```sh
./gradlew build
```

On Windows PowerShell:

```powershell
.\gradlew.bat build
```

Unit tests cover service logic. Kafka integration tests use embedded Kafka. Database Testcontainers tests require Docker; where a test is configured to skip without a Docker runtime, it will be reported as skipped. For local standalone service runs, start PostgreSQL, Redis, Kafka, and Eureka first, then run for example:

```sh
./gradlew :notification-service:bootRun
```

`application.yml` defaults target local development infrastructure (`localhost` and H2 where configured). Compose overrides database, Redis, Kafka, and Eureka addresses for the container network.

## Event flow

- Product creation publishes `ProductCreated`; inventory initializes stock.
- Order placement/edit publishes order events; inventory reserves stock and responds on Kafka.
- A successful payment webhook publishes `PaymentSucceeded`; order confirms, inventory commits, cart clears, and the notification consumer logs the status notification.
- Failed payment cancels the order and releases reserved stock. Cancellation and edits trigger release/cancel/refund actions as applicable.
- Admin status updates publish `OrderStatusChanged`; notification-service logs a development email addressed to the order owner.

The Saga uses at-least-once Kafka delivery, idempotent state transitions, retries, and dead-letter topics. It does not use a transactional outbox yet, so a process crash between a database commit and event publication remains a delivery risk.
