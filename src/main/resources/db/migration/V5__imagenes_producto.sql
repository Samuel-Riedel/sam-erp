-- One optional photo per product, already reduced by the app. Kept in the database so the daily backup includes it.
CREATE TABLE producto_imagenes (
    producto_id  BIGINT  PRIMARY KEY REFERENCES productos (id) ON DELETE CASCADE,
    datos        BYTEA   NOT NULL,   -- JPEG
    CONSTRAINT ck_imagen_tamano CHECK (octet_length(datos) <= 204800)
);
-- 0 = no photo; goes up on every change so the app knows its cached copy is old
ALTER TABLE productos ADD COLUMN imagen_version INTEGER NOT NULL DEFAULT 0;
