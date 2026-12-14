-- =============================================================================
-- V2: credentials version of each account.
-- Every login token carries the version it was issued with ("cv" claim).
-- Changing or resetting a password adds 1, so every token issued before is
-- rejected at once: the change closes all older sessions (e.g. a lost phone).
-- =============================================================================
ALTER TABLE usuarios
    ADD COLUMN version_credenciales INTEGER NOT NULL DEFAULT 0
        CONSTRAINT ck_usuarios_version_credenciales CHECK (version_credenciales >= 0);

COMMENT ON COLUMN usuarios.version_credenciales IS
    'Sube en 1 con cada cambio o restablecimiento de contraseña; los tokens con un número anterior dejan de valer.';
