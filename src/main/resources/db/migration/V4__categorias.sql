-- Product categories with their own codes (CAS-0001, VEH-0001). One level only.
CREATE TABLE categorias (
    id             BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre         VARCHAR(60)  NOT NULL,
    prefijo        VARCHAR(3)   NOT NULL,
    ultimo_numero  INTEGER      NOT NULL DEFAULT 0,   -- last code number handed out
    creado_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_categorias_prefijo UNIQUE (prefijo),
    CONSTRAINT ck_categorias_prefijo CHECK (prefijo ~ '^[A-Z]{3}$')
);
CREATE UNIQUE INDEX uq_categorias_nombre ON categorias (lower(nombre));

ALTER TABLE productos ADD COLUMN categoria_id BIGINT REFERENCES categorias (id) ON DELETE RESTRICT;
-- existing codes are kept; from now on the trigger below assigns them
ALTER TABLE productos ALTER COLUMN codigo_sku DROP EXPRESSION;
ALTER TABLE productos ALTER COLUMN codigo_sku SET NOT NULL;

-- A code is assigned once. It changes only when a product without category gets
-- its first one (PROD-0007 -> CAS-0001); after that it never changes.
CREATE FUNCTION asignar_codigo_producto() RETURNS trigger AS $$
DECLARE
    letras VARCHAR(3);
    numero INTEGER;
BEGIN
    IF TG_OP = 'UPDATE' THEN
        NEW.codigo_sku := OLD.codigo_sku;
        IF OLD.categoria_id IS NOT NULL OR NEW.categoria_id IS NULL THEN
            RETURN NEW;
        END IF;
    END IF;

    IF NEW.categoria_id IS NULL THEN
        NEW.codigo_sku := 'PROD-' || CASE WHEN NEW.id < 10000 THEN lpad(NEW.id::text, 4, '0') ELSE NEW.id::text END;
    ELSE
        -- the row lock of this UPDATE makes two simultaneous products wait their turn
        UPDATE categorias SET ultimo_numero = ultimo_numero + 1 WHERE id = NEW.categoria_id
            RETURNING prefijo, ultimo_numero INTO letras, numero;
        NEW.codigo_sku := letras || '-' || CASE WHEN numero < 10000 THEN lpad(numero::text, 4, '0') ELSE numero::text END;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_codigo_producto BEFORE INSERT OR UPDATE ON productos
    FOR EACH ROW EXECUTE FUNCTION asignar_codigo_producto();
