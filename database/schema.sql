-- =============================================================================
-- SAM — Esquema MVP v1.0 (PostgreSQL 16)
-- =============================================================================
-- Tablas: usuarios, productos, clientes, movimientos_inventario (kardex).
-- Zona horaria: America/Tegucigalpa (UTC-6). Momentos en TIMESTAMPTZ, fechas
-- de recompra en DATE.
--
-- Se ejecuta como sam_user dentro de sam_db, en una sola transacción:
--
--   docker exec -i homelab-postgres psql -U sam_user -d sam_db \
--     -v ON_ERROR_STOP=1 -1 < database/schema.sql
--
-- El archivo no lleva BEGIN/COMMIT a propósito: así se puede probar con
-- ROLLBACK, y en la Tarea 1.3 servirá tal cual como V1__schema_inicial.sql
-- de Flyway (Flyway ya abre su propia transacción).
-- =============================================================================


-- -----------------------------------------------------------------------------
-- usuarios: cuentas y roles (Regla 6)
-- -----------------------------------------------------------------------------
CREATE TABLE usuarios (
    id             BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre         VARCHAR(100) NOT NULL,
    username       VARCHAR(50)  NOT NULL,
    password_hash  VARCHAR(255) NOT NULL,                 -- BCrypt
    rol            VARCHAR(20)  NOT NULL,
    activo         BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_usuarios_username UNIQUE (username),
    CONSTRAINT ck_usuarios_rol      CHECK (rol IN ('SUPER_USER', 'ADMIN', 'USER'))
);


-- -----------------------------------------------------------------------------
-- productos: catálogo y stock actual (Reglas 2 y 5)
-- -----------------------------------------------------------------------------
CREATE TABLE productos (
    id             BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- PROD-0001 ... PROD-9999, y a partir de ahí PROD-10000 (nunca se trunca)
    codigo_sku     VARCHAR(20)  GENERATED ALWAYS AS (
                       'PROD-' || CASE WHEN id < 10000 THEN lpad(id::text, 4, '0')
                                       ELSE id::text END
                   ) STORED,
    nombre         VARCHAR(150) NOT NULL,
    presentacion   VARCHAR(100),                          -- p. ej. "Galón 3.78 L"
    stock_actual   INTEGER      NOT NULL DEFAULT 0,
    stock_minimo   INTEGER      NOT NULL DEFAULT 0,
    activo         BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_productos_codigo_sku  UNIQUE (codigo_sku),
    CONSTRAINT ck_productos_stock_actual CHECK (stock_actual >= 0),   -- Regla 2
    CONSTRAINT ck_productos_stock_minimo CHECK (stock_minimo >= 0)
);


-- -----------------------------------------------------------------------------
-- clientes: directorio y ciclo de recompra (Reglas 4 y 5)
-- -----------------------------------------------------------------------------
CREATE TABLE clientes (
    id                        BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- CLI-0001 ... CLI-9999, y a partir de ahí CLI-10000
    codigo_cliente            VARCHAR(20)  GENERATED ALWAYS AS (
                                  'CLI-' || CASE WHEN id < 10000 THEN lpad(id::text, 4, '0')
                                                 ELSE id::text END
                              ) STORED,
    nombre                    VARCHAR(150) NOT NULL,
    telefono                  VARCHAR(30),
    tipo_cliente              VARCHAR(20)  NOT NULL,
    frecuencia_recompra_dias  INTEGER      NOT NULL DEFAULT 30,
    direccion                 VARCHAR(255),
    notas                     TEXT,
    activo                    BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en                 TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_clientes_codigo_cliente UNIQUE (codigo_cliente),
    CONSTRAINT ck_clientes_tipo_cliente   CHECK (tipo_cliente IN ('MAYORISTA', 'DETALLE')),
    CONSTRAINT ck_clientes_frecuencia     CHECK (frecuencia_recompra_dias > 0)
);


-- -----------------------------------------------------------------------------
-- movimientos_inventario: kardex inmutable (Reglas 3 y 4)
-- -----------------------------------------------------------------------------
CREATE TABLE movimientos_inventario (
    id                        BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    producto_id               BIGINT       NOT NULL,
    cliente_id                BIGINT,                    -- solo cuando aplica
    usuario_id                BIGINT       NOT NULL,     -- quién lo registró
    tipo_movimiento           VARCHAR(10)  NOT NULL,
    cantidad                  INTEGER      NOT NULL,
    motivo                    VARCHAR(255),
    fecha_proxima_recompra    DATE,                      -- fecha en Honduras
    alerta_recompra_atendida  BOOLEAN      NOT NULL DEFAULT FALSE,
    fecha_movimiento          TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT fk_movimientos_producto FOREIGN KEY (producto_id)
        REFERENCES productos (id) ON DELETE RESTRICT,
    CONSTRAINT fk_movimientos_cliente  FOREIGN KEY (cliente_id)
        REFERENCES clientes (id)  ON DELETE RESTRICT,
    CONSTRAINT fk_movimientos_usuario  FOREIGN KEY (usuario_id)
        REFERENCES usuarios (id)  ON DELETE RESTRICT,

    CONSTRAINT ck_movimientos_tipo     CHECK (tipo_movimiento IN ('ENTRADA', 'SALIDA')),
    CONSTRAINT ck_movimientos_cantidad CHECK (cantidad > 0),
    -- Una fecha de recompra solo tiene sentido en una SALIDA a un cliente.
    CONSTRAINT ck_movimientos_recompra CHECK (
        fecha_proxima_recompra IS NULL
        OR (tipo_movimiento = 'SALIDA' AND cliente_id IS NOT NULL)
    )
);

-- Kardex paginado: lo más reciente primero, en general y por producto.
CREATE INDEX ix_movimientos_fecha
    ON movimientos_inventario (fecha_movimiento DESC);
CREATE INDEX ix_movimientos_producto_fecha
    ON movimientos_inventario (producto_id, fecha_movimiento DESC);

-- Índices para las FK que no quedan cubiertas por los anteriores.
CREATE INDEX ix_movimientos_cliente ON movimientos_inventario (cliente_id);
CREATE INDEX ix_movimientos_usuario ON movimientos_inventario (usuario_id);

-- Panel "Clientes por contactar": solo alertas pendientes, ordenadas por fecha.
CREATE INDEX ix_movimientos_recompras_pendientes
    ON movimientos_inventario (fecha_proxima_recompra)
    WHERE alerta_recompra_atendida = FALSE
      AND fecha_proxima_recompra IS NOT NULL;

-- Regla 4 también en la base: como mucho UNA alerta pendiente por
-- (cliente, producto). El servicio cierra la anterior antes de insertar la
-- nueva; si alguna vez no lo hiciera, este índice rechaza el duplicado.
CREATE UNIQUE INDEX uq_movimientos_alerta_pendiente
    ON movimientos_inventario (cliente_id, producto_id)
    WHERE alerta_recompra_atendida = FALSE
      AND fecha_proxima_recompra IS NOT NULL;


-- -----------------------------------------------------------------------------
-- Regla 3 en la base: el kardex no se borra ni se reescribe.
-- Lo único que se puede cambiar de un movimiento es alerta_recompra_atendida.
-- Los errores se corrigen con un movimiento compensatorio.
-- -----------------------------------------------------------------------------
CREATE FUNCTION fn_movimientos_inmutables() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'El kardex es inmutable: no se puede borrar el movimiento %', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;

    IF (NEW.id, NEW.producto_id, NEW.cliente_id, NEW.usuario_id, NEW.tipo_movimiento,
        NEW.cantidad, NEW.motivo, NEW.fecha_proxima_recompra, NEW.fecha_movimiento)
       IS DISTINCT FROM
       (OLD.id, OLD.producto_id, OLD.cliente_id, OLD.usuario_id, OLD.tipo_movimiento,
        OLD.cantidad, OLD.motivo, OLD.fecha_proxima_recompra, OLD.fecha_movimiento)
    THEN
        RAISE EXCEPTION 'El kardex es inmutable: en el movimiento % solo se puede cambiar alerta_recompra_atendida', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_movimientos_inmutables
    BEFORE UPDATE OR DELETE ON movimientos_inventario
    FOR EACH ROW EXECUTE FUNCTION fn_movimientos_inmutables();
