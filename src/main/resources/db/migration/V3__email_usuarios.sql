-- =============================================================================
-- V3: optional email per account, so people can log in with their username OR
-- their email. Accounts without email (NULL) keep logging in with the username.
--
-- * Stored in lowercase (the app lowercases it), so "Ana@Gmail.com" and
--   "ana@gmail.com" are the same email and only one account can have it.
-- * UNIQUE allows any number of NULLs: many accounts can have no email.
-- * Usernames can never contain "@": that is how the login tells an email from
--   a username.
-- =============================================================================
ALTER TABLE usuarios
    ADD COLUMN email VARCHAR(254),
    ADD CONSTRAINT uq_usuarios_email               UNIQUE (email),
    ADD CONSTRAINT ck_usuarios_email_minusculas    CHECK (email = lower(email)),
    ADD CONSTRAINT ck_usuarios_email_arroba        CHECK (email LIKE '_%@_%'),
    ADD CONSTRAINT ck_usuarios_username_sin_arroba CHECK (position('@' IN username) = 0);

COMMENT ON COLUMN usuarios.email IS
    'Opcional. En minúsculas y único. Permite entrar con el email en vez del usuario.';
