#!/bin/sh
# =============================================================================
# Runs ONCE, the first time the production database volume is created
# (postgres image: /docker-entrypoint-initdb.d). Same setup as the homelab's
# database/00_provision_sam_db.sql:
#   - sam_user: the app's role, can log in and nothing else (not superuser).
#   - sam_db: owned by sam_user, UTF-8, official Honduras time.
# The superuser (POSTGRES_USER) is only for administration and backups.
# Passwords come from the environment (.env.prod), never from this file.
# =============================================================================
set -eu

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
	-v sam_password="$SAM_DB_PASSWORD" <<'SQL'
CREATE ROLE sam_user LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION PASSWORD :'sam_password';
CREATE DATABASE sam_db OWNER sam_user ENCODING 'UTF8' TEMPLATE template0;
ALTER DATABASE sam_db SET timezone TO 'America/Tegucigalpa';
ALTER ROLE sam_user IN DATABASE sam_db SET timezone TO 'America/Tegucigalpa';
REVOKE ALL ON DATABASE sam_db FROM PUBLIC;
SQL
