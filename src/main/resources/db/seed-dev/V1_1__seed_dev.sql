-- =============================================================================
-- SAM — Datos de prueba SOLO para desarrollo (perfil "dev")
-- =============================================================================
-- Flyway solo lee esta carpeta (db/seed-dev) con el perfil dev activo; en
-- producción no existe. Se numera V1_1 para ir justo después del esquema V1 sin
-- ocupar números de las migraciones reales (V2, V3, ...).
--
-- Cuentas: dev_super (SUPER_USER), dev_admin (ADMIN), dev_user (USER).
-- Las tres comparten una contraseña aleatoria de desarrollo: aquí solo está
-- su hash BCrypt; el texto está en el .env local (DEV_SEED_PASSWORD).
--
-- El stock inicial entra como movimientos ENTRADA (Regla 3: todo cambio de
-- stock queda en el kardex), y dos SALIDAS antiguas dejan recompras pendientes
-- para probar el panel "Clientes por contactar".
-- =============================================================================


-- Usuarios ---------------------------------------------------------------------
INSERT INTO usuarios (nombre, username, password_hash, rol) VALUES
    ('Samuel (desarrollador)', 'dev_super', '$2a$10$vYMkzSiq8osY2j9ikS//gO.IMqDTIFW0pt7lqlRB1/J9dkyKhHYUC', 'SUPER_USER'),
    ('Carlos (dueño)',         'dev_admin', '$2a$10$vYMkzSiq8osY2j9ikS//gO.IMqDTIFW0pt7lqlRB1/J9dkyKhHYUC', 'ADMIN'),
    ('María (operadora)',      'dev_user',  '$2a$10$vYMkzSiq8osY2j9ikS//gO.IMqDTIFW0pt7lqlRB1/J9dkyKhHYUC', 'USER');


-- Productos (PROD-0001 ... PROD-0005), con stock 0: el stock entra abajo -------
INSERT INTO productos (nombre, presentacion, stock_minimo) VALUES
    ('Cloro líquido',                    'Galón 3.78 L',      10),
    ('Desinfectante multiusos lavanda',  'Galón 3.78 L',       8),
    ('Jabón líquido lavaplatos limón',   'Botella 750 ml',    12),
    ('Detergente en polvo',              'Bolsa 1 kg',        15),
    ('Suavizante de ropa',               'Galón 3.78 L',       6);


-- Clientes (CLI-0001 ... CLI-0003), con ciclos de 15, 30 y 45 días -------------
INSERT INTO clientes (nombre, telefono, tipo_cliente, frecuencia_recompra_dias, direccion, notas) VALUES
    ('Pulpería La Esperanza', '+504 9000-0001', 'MAYORISTA', 15, 'Col. Kennedy, Tegucigalpa',  'Datos de prueba'),
    ('Juan Pérez',            '+504 9000-0002', 'DETALLE',   30, 'Barrio El Centro, Comayagua', 'Datos de prueba'),
    ('Hotel Los Pinos',       '+504 9000-0003', 'MAYORISTA', 45, 'Valle de Ángeles',          'Datos de prueba');


-- Stock inicial: una ENTRADA por producto, hace 40 días, registrada por dev_admin
INSERT INTO movimientos_inventario (producto_id, usuario_id, tipo_movimiento, cantidad, motivo, fecha_movimiento)
SELECT p.id, u.id, 'ENTRADA', s.cantidad, 'Inventario inicial (datos de prueba)', now() - interval '40 days'
FROM (VALUES ('PROD-0001', 40), ('PROD-0002', 25), ('PROD-0003', 8),     -- PROD-0003 queda bajo el mínimo
             ('PROD-0004', 30), ('PROD-0005', 20)) AS s (sku, cantidad)
JOIN productos p ON p.codigo_sku = s.sku
JOIN usuarios  u ON u.username   = 'dev_admin';


-- Ventas antiguas que dejan recompras pendientes, registradas por dev_user:
--   CLI-0001 (15 días) compró hace 14 días -> le toca mañana
--   CLI-0002 (30 días) compró hace 32 días -> lleva 2 días de retraso
INSERT INTO movimientos_inventario
    (producto_id, cliente_id, usuario_id, tipo_movimiento, cantidad, motivo, fecha_proxima_recompra, fecha_movimiento)
SELECT p.id, c.id, u.id, 'SALIDA', v.cantidad, 'Venta (datos de prueba)',
       ((now() - v.hace) AT TIME ZONE 'America/Tegucigalpa')::date + c.frecuencia_recompra_dias,
       now() - v.hace
FROM (VALUES ('PROD-0001', 'CLI-0001', 6, interval '14 days'),
             ('PROD-0003', 'CLI-0002', 2, interval '32 days')) AS v (sku, cliente, cantidad, hace)
JOIN productos p ON p.codigo_sku     = v.sku
JOIN clientes  c ON c.codigo_cliente = v.cliente
JOIN usuarios  u ON u.username       = 'dev_user';


-- stock_actual = entradas - salidas, calculado desde el kardex -----------------
UPDATE productos p
SET stock_actual = k.saldo
FROM (SELECT producto_id,
             sum(CASE WHEN tipo_movimiento = 'ENTRADA' THEN cantidad ELSE -cantidad END) AS saldo
      FROM movimientos_inventario
      GROUP BY producto_id) AS k
WHERE k.producto_id = p.id;
