-- Connect to the default "postgres" database as a PostgreSQL administrator.
-- Set the shared application role password separately in pgAdmin or with psql's \password command.
-- CREATE DATABASE cannot run inside a transaction; execute this file in autocommit mode.

CREATE ROLE ecomm LOGIN;

CREATE DATABASE auth OWNER ecomm;
CREATE DATABASE catalog OWNER ecomm;
CREATE DATABASE "order" OWNER ecomm;
CREATE DATABASE payment OWNER ecomm;

REVOKE CONNECT, TEMP ON DATABASE auth FROM PUBLIC;
REVOKE CONNECT, TEMP ON DATABASE catalog FROM PUBLIC;
REVOKE CONNECT, TEMP ON DATABASE "order" FROM PUBLIC;
REVOKE CONNECT, TEMP ON DATABASE payment FROM PUBLIC;
GRANT CONNECT ON DATABASE auth TO ecomm;
GRANT CONNECT ON DATABASE catalog TO ecomm;
GRANT CONNECT ON DATABASE "order" TO ecomm;
GRANT CONNECT ON DATABASE payment TO ecomm;
