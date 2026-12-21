#!/bin/sh
set -eu

psql --no-psqlrc --set=ON_ERROR_STOP=1 \
  --username="$POSTGRES_USER" \
  --dbname="$POSTGRES_DB" <<'SQL'
\getenv app_username APP_DB_USERNAME
\getenv app_password APP_DB_PASSWORD

CREATE ROLE :"app_username" LOGIN PASSWORD :'app_password';

CREATE DATABASE auth OWNER :"app_username";
CREATE DATABASE catalog OWNER :"app_username";
CREATE DATABASE "order" OWNER :"app_username";
CREATE DATABASE payment OWNER :"app_username";

REVOKE CONNECT, TEMP ON DATABASE auth FROM PUBLIC;
REVOKE CONNECT, TEMP ON DATABASE catalog FROM PUBLIC;
REVOKE CONNECT, TEMP ON DATABASE "order" FROM PUBLIC;
REVOKE CONNECT, TEMP ON DATABASE payment FROM PUBLIC;
GRANT CONNECT ON DATABASE auth TO :"app_username";
GRANT CONNECT ON DATABASE catalog TO :"app_username";
GRANT CONNECT ON DATABASE "order" TO :"app_username";
GRANT CONNECT ON DATABASE payment TO :"app_username";
SQL
