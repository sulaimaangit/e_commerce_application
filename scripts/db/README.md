# Database bootstrap

`bootstrap-local.sql` is a one-time bootstrap for a locally installed PostgreSQL server. It intentionally contains no passwords. In pgAdmin 4, connect to the server as the PostgreSQL administrator, open Query Tool on the default `postgres` database, run the role statement and then each `CREATE DATABASE` statement separately in autocommit mode. Set the shared `ecommerce_app` role password in pgAdmin role properties using `APP_DB_PASSWORD` from ignored `backend/.env`.

```powershell
psql -h localhost -p 5432 -U postgres -d postgres -f scripts\db\bootstrap-local.sql
```

After running the SQL file, open an interactive session with `psql -h localhost -p 5432 -U postgres -d postgres` and set the role password interactively so it is not echoed or placed in a command or SQL file:

```text
\password ecommerce_app
```

The database name can be passed as `--dbname="order"`; the SQL identifier itself must be `"order"`.

The script creates one login role and four databases; `ecommerce_app` owns and can connect to all four. This shared role is simpler but reduces isolation between services. The `order` identifier is quoted because it is a SQL keyword. `psql -f` sends statements separately; in pgAdmin run each `CREATE DATABASE` statement individually because PostgreSQL forbids it inside a transaction. The application schemas are then created and upgraded by each service's Flyway migrations. Do not rerun this script after the role/databases exist.

The Compose-only `bootstrap-container.sh` is run automatically only when the optional `local-db-container` profile initializes a brand-new `postgres-data` volume. It uses the shared role password environment variable and creates the same lowercase databases. An existing volume is never reinitialized by this script.
