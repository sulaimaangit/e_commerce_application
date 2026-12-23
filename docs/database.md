# PostgreSQL setup, migration and operations

The three service databases use one shared application login:

| Service | Database (`DB_NAME`) | Shared login (`DB_USERNAME`) |
|---|---|---|
| Auth | `auth` | `ecomm` |
| Catalog | `catalog` | `ecomm` |
| Order | `order` | `ecomm` |

The `order` identifier is quoted in SQL DDL and SQL statements: `CREATE DATABASE "order" OWNER ecomm;`. When connecting with a client option such as `psql --dbname="order"`, the quotes are shell argument delimiters; the database name itself is `order`. JDBC uses `/order` in the URL.

Payments live in the `order` database (tables `payments` and `payment_webhook_events`, created by order-service's migration `V9__payments.sql`). They used to be in a separate `payment` database owned by the retired payment-service; see [Moving payments into the order database](#moving-payments-into-the-order-database).

The shared `ecomm` login owns and can connect to all three databases. This is simpler to configure but provides less isolation: a compromised service credential can access every database. Flyway alone creates and upgrades application schemas; all services keep `spring.jpa.hibernate.ddl-auto=none` and `spring.flyway.baseline-on-migrate=true`. The three datasource URLs are assembled in their service `application.yml` files from `DB_HOST`, `DB_PORT`, `DB_NAME`, and `DB_SSL_MODE`; username and password also come from environment variables. Tests continue to override the datasource with Testcontainers and do not connect to a developer database.

## Local PostgreSQL 18 and pgAdmin 4

1. Install PostgreSQL 18 and pgAdmin 4. Start the local PostgreSQL server and confirm it listens on port 5432. Keep the PostgreSQL administrator password private.
2. Copy `backend/.env.example` to the ignored `backend/.env`. Set one strong `APP_DB_PASSWORD` for the shared `ecomm` role and keep all three database names exactly as shown in the table. Set `DB_HOST=host.docker.internal`, `DB_PORT=5432`, `DB_SSL_MODE=disable`, and `TARGET_DB_HOST=localhost`.
3. In pgAdmin, register/connect to the local server with host `localhost`, port `5432`, maintenance database `postgres`, and your local administrator account. Open Query Tool on `postgres`, run the role statement, then execute each `CREATE DATABASE` statement separately in autocommit mode. `CREATE DATABASE` cannot run in a transaction. Set the shared role password from `.env` in pgAdmin role properties; the SQL bootstrap file intentionally contains no password. This is a one-time bootstrap; do not rerun it after the role/databases exist. The short companion instructions are in `scripts/db/README.md`.
4. In pgAdmin, connect to each of `auth`, `catalog`, and `order` to browse the service schema. Each service uses `ecomm`; use the local PostgreSQL administrator only for setup and inspection.
5. From the repository root, validate and start the application stack:

   ```powershell
   docker compose --env-file backend\.env -f backend\docker-compose.yml config --quiet
   docker compose --env-file backend\.env -f backend\docker-compose.yml up --build -d
   ```

On Linux, Compose adds `host.docker.internal:host-gateway` to each database-owning service. The default Compose path has no PostgreSQL service and does not depend on one. Its readiness health checks include the datasource `db` indicator, so a service is not healthy until its database is reachable.

### Optional PostgreSQL container

For development machines without a local install, set `DB_HOST=postgres` and `DB_SSL_MODE=disable` in `.env`, then run:

```powershell
docker compose --env-file backend\.env -f backend\docker-compose.yml --profile local-db-container up --build -d
```

The `postgres` service is under the `local-db-container` profile and uses the existing `postgres-data` volume. `scripts/db/bootstrap-container.sh` creates the lowercase databases and shared role only when PostgreSQL initializes a brand-new volume. It does not modify an initialized volume. The same `.env` `APP_DB_USERNAME` and `APP_DB_PASSWORD` are used by app containers and the database bootstrap. Do not remove `postgres-data` or run `docker compose down -v`.

## Container-to-local data migration

Use this only when moving data from the old Compose container to the new local PostgreSQL instance. The source databases are the legacy names `Users`, `Catalog`, `Orders`, and `Payments`; destination names are `auth`, `catalog`, `order`, and `payment`. (This historical move predates the payment merge: create the `payment` database by hand for it, then follow the next section.)

1. Keep the existing `.env` `POSTGRES_USER` and `POSTGRES_PASSWORD` values that can access the source volume. Set the shared app-role credentials and target settings from `.env.example`. The migration script uses `TARGET_DB_HOST=localhost` for the host-side target while Compose services continue using `DB_HOST=host.docker.internal`.
2. Stop writes from the application services. Do not stop or remove the source data volume. If needed, start only the old database service with its retained volume:

   ```powershell
   docker compose --env-file backend\.env -f backend\docker-compose.yml --profile local-db-container up -d postgres
   ```

3. Run the PowerShell migration on Windows:

   ```powershell
   .\scripts\db\migrate-container-to-local.ps1
   ```

   Or use bash:

   ```sh
   bash scripts/db/migrate-container-to-local.sh
   ```

Both scripts dump each legacy database from the running container, refuse to restore into a destination containing tables, restore transactionally with the shared app role, and compare row counts for every non-system table. Custom-format dumps are retained under `backups/postgres-migration/`. The source container and `postgres-data` volume are not deleted or modified by the migration. Review every row-count result before restarting application writers against the local server.

If a migration is interrupted after a database was restored, the scripts intentionally refuse to overwrite that non-empty destination on retry. Inspect the database and retained dump manually; do not drop or truncate data as an automatic recovery step.

## Moving payments into the order database

Run this once on a database that still has a `payment` database with data, after the merged order-service has started at least once (its Flyway migration creates the tables) and the old payment-service is stopped:

```sh
bash scripts/backup-postgres.sh                                  # auth, catalog, order
pg_dump --format=custom --dbname=payment > backups/payment-before-merge.dump   # the old payment database
bash scripts/db/merge-payment-into-order.sh
```

The script copies payments and webhook records (keeping their ids), processed-event markers (prefixed `payment:`), unexpired idempotency keys and unpublished outbox events into the `order` database. It refuses to run when `order` already has payments, and it never modifies the `payment` database; drop that yourself once the result is verified. New installations have no `payment` database at all.

## Backup and restore

The existing scripts now connect to the configured PostgreSQL host rather than executing inside Compose. They load only database settings from `backend/.env` if present; variables already exported in the shell take precedence. `TARGET_DB_HOST` is for host-side tools (usually `localhost` locally, the RDS endpoint for an AWS backup); `DB_HOST` is the hostname passed to app containers. They use the shared `APP_DB_USERNAME` and `APP_DB_PASSWORD`.

```sh
bash scripts/backup-postgres.sh
bash scripts/restore-postgres.sh backups/postgres/catalog-YYYYMMDD-HHMMSS.dump catalog
```

Backups are custom-format, restricted to mode `0600`, and the newest seven are kept per database. Restore accepts only the three canonical database names, requires the target database to exist and contain no user tables, and never creates, drops, truncates, or overwrites a database. The `order` value is passed as one quoted command-line argument; SQL that refers to it as an identifier must use `"order"`. Protect backups as sensitive customer data, encrypt them before off-host storage, and test restore procedures regularly.

## AWS RDS readiness

Create a private RDS for PostgreSQL 18 instance (or supported compatible version), place it in private subnets, disable public accessibility, and allow inbound 5432 only from the application network/security group. Create the three databases and shared `ecomm` login through the RDS administrative connection; do not run the application as the RDS master user. The shared credential can access all three databases.

Use `backend/.env.aws.example` only as a variable-name template. Set:

- `DB_HOST` and `TARGET_DB_HOST` to the private RDS endpoint.
- `DB_PORT=5432`, `DB_SSL_MODE=require` (or `verify-full` when the RDS CA is trusted by the PostgreSQL JDBC driver).
- `SPRING_PROFILES_ACTIVE=aws,filelog`.
- The shared `APP_DB_PASSWORD`, JWT key, bootstrap-admin password, and payment credentials from AWS Secrets Manager or SSM Parameter Store. Inject these at runtime; do not store production secrets in `.env`, an image, or source control.

The three `application-aws.yml` files set per-instance Hikari maximum pool sizes of 5 (auth), 4 (catalog) and 5 (order, which also serves payments), for 14 connections per complete application instance. They use a 10-second Hikari acquisition timeout, a 10-second JDBC connection timeout, a 5-second validation timeout, and a 25-minute maximum connection lifetime. Before scaling, budget `14 × application instances`, plus migrations, monitoring and administrative reserve, against the RDS `max_connections`; reduce pool sizes or increase RDS capacity as needed. `verify-full` additionally requires the appropriate RDS CA trust configuration.

### pgAdmin access to private RDS

Do not make RDS publicly accessible for pgAdmin. Connect from an authorized bastion in the VPC, or use AWS Systems Manager port forwarding to an SSM-managed instance that can reach the RDS endpoint. Example SSM tunnel (replace placeholders):

```sh
aws ssm start-session \
  --target i-INSTANCE_ID \
  --document-name AWS-StartPortForwardingSessionToRemoteHost \
  --parameters '{"host":["RDS_ENDPOINT"],"portNumber":["5432"],"localPortNumber":["15432"]}'
```

In pgAdmin, register the server with host `localhost`, port `15432`, the target database and an authorized user. Keep TLS enabled to RDS even through the tunnel. The SSM instance needs the relevant SSM permissions and network access to port 5432; the RDS security group should allow the instance/security-group path, not public internet access.

### Local-to-RDS move order

1. Quiesce application writes and take a verified local backup with `scripts/backup-postgres.sh`.
2. Create the three empty canonical databases owned by `ecomm` on RDS; load its password into the runtime secret provider.
3. Restore the three local custom-format dumps to the matching empty RDS databases with `scripts/restore-postgres.sh` and `TARGET_DB_HOST` set to the RDS endpoint.
4. Run each service once with the RDS connection variables and `aws` profile so Flyway checks/baselines the restored schema and applies pending migrations. Keep Hibernate DDL disabled.
5. Compare row counts, verify the health/readiness endpoints and a gateway-backed order/payment flow, then switch the deployed services to the RDS environment variables. Retain the local database and backups until the cutover is accepted.

Enable automated RDS backups with an appropriate retention period and take a manual snapshot before migrations or major upgrades. Use logical `pg_dump` backups for portable exports and restore testing; snapshots support point-in-time recovery but do not replace logical validation.

## Build and tests

The service integration tests create their own PostgreSQL Testcontainers and do not require local PostgreSQL or RDS. Run `./gradlew build` from `backend/` (or `.\gradlew.bat build` on Windows); Docker must be available for Testcontainers tests. Do not point test runs at a developer or production database.
