-- =============================================================================
-- SAM — Provisión de sam_db y sam_user en el PostgreSQL existente del homelab
-- =============================================================================
-- Servidor : contenedor Docker existente `homelab-postgres` (postgres:16-alpine)
--            NO se crea ningún contenedor nuevo.
-- Ejecutar : como superusuario `homelab_admin`, conectado a la BD `postgres`:
--
--   docker exec -i homelab-postgres psql -U homelab_admin -d postgres \
--     < database/00_provision_sam_db.sql
--
-- Es idempotente: si el rol o la base ya existen, no los vuelve a crear.
-- La contraseña NO va en este archivo; se fija después con \password (ver abajo).
-- =============================================================================

\set ON_ERROR_STOP on

-- 1. Rol de aplicación: puede iniciar sesión y nada más (sin superusuario,
--    sin crear bases ni roles).
SELECT 'CREATE ROLE sam_user LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION'
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sam_user')
\gexec

-- 2. Base de datos dedicada, propiedad de sam_user, en UTF-8.
SELECT 'CREATE DATABASE sam_db OWNER sam_user ENCODING ''UTF8'' TEMPLATE template0'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'sam_db')
\gexec

-- 3. Zona horaria oficial de Honduras (UTC-6, sin horario de verano).
--    El servidor está en UTC, así que se fija a nivel de base de datos y,
--    por si acaso, también para sam_user dentro de sam_db (el ajuste por rol
--    tiene prioridad sobre el de la base).
ALTER DATABASE sam_db SET timezone TO 'America/Tegucigalpa';
ALTER ROLE sam_user IN DATABASE sam_db SET timezone TO 'America/Tegucigalpa';

-- 4. Aislamiento: los demás roles del homelab (todo_user, valheim_user, ...)
--    no pueden conectarse a sam_db. El dueño (sam_user) conserva el acceso.
REVOKE ALL ON DATABASE sam_db FROM PUBLIC;

-- 5. Comprobación rápida de lo creado.
SELECT d.datname                          AS base,
       pg_get_userbyid(d.datdba)          AS dueno,
       pg_encoding_to_char(d.encoding)    AS encoding,
       s.setconfig                        AS ajustes
FROM pg_database d
LEFT JOIN pg_db_role_setting s ON s.setdatabase = d.oid
WHERE d.datname = 'sam_db';

-- =============================================================================
-- Después de este script (interactivo, la contraseña no queda en el historial):
--
--   docker exec -it homelab-postgres psql -U homelab_admin -d postgres -c '\password sam_user'
--
-- Verificación de zona horaria, entrando como sam_user por TCP (así sí se
-- comprueba la contraseña, igual que lo hará Spring Boot):
--
-- (dentro del contenedor, localhost entra sin contraseña; por eso se usa la
--  IP del propio contenedor, que sí pasa por scram-sha-256)
--
--   docker exec -it homelab-postgres sh -c 'psql -h "$(hostname -i)" -U sam_user -d sam_db -c "SHOW timezone; SELECT now(), EXTRACT(timezone FROM now())/3600 AS utc_offset_horas;"'
--
-- Resultado esperado: TimeZone = America/Tegucigalpa y utc_offset_horas = -6
-- =============================================================================
