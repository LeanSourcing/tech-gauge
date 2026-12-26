#!/bin/sh
# Creates the application's restricted database role (AUD-09). Runs once, when the database volume is first created
# (the official PostgreSQL image executes /docker-entrypoint-initdb.d on an empty data directory only).
# The role can log in and nothing else: no superuser, CREATEDB or CREATEROLE, and no membership in the owner role.
# Migration 023 grants it the table privileges (and none on UPDATE, DELETE or TRUNCATE of audit_log).
# Needs DB_APP_USERNAME and DB_APP_PASSWORD in the environment; POSTGRES_USER is the owner account.
# The image's entrypoint executes this file when it is executable and sources it otherwise (a checkout may lose the
# executable bit), so it must be safe either way: no shell options and no exit here. The entrypoint runs with
# set -e, so the failing checks and psql (ON_ERROR_STOP) stop the initialisation.

: "${DB_APP_USERNAME:?Set DB_APP_USERNAME}"
: "${DB_APP_PASSWORD:?Set DB_APP_PASSWORD}"

# psql quotes the name as an identifier (:"...") and the password as a literal (:'...')
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v app_user="$DB_APP_USERNAME" -v app_password="$DB_APP_PASSWORD" <<'SQL'
CREATE ROLE :"app_user" WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION PASSWORD :'app_password';
SQL
