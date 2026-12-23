package com.sam.erp.inventario;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.sam.erp.SamErpApplication;
import com.sam.erp.inventario.dto.KardexItemResponse;
import com.sam.erp.inventario.dto.ResumenVentasResponse.ClienteVentas;

/**
 * Read-only SQL for the kardex history and the repurchase dashboard. Plain SQL
 * here because these screens join four tables, need paging, and must use the
 * partial index on pending reminders; nothing here ever writes.
 */
@Repository
public class InventarioConsultas {

	private static final ZoneId HONDURAS = ZoneId.of(SamErpApplication.ZONA_HORARIA);

	private final NamedParameterJdbcTemplate jdbc;

	public InventarioConsultas(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Kardex page, newest first. A null filter means "all": {@code productoId}
	 * null = every product, {@code clienteId} null = every customer (and also the
	 * movements without one).
	 */
	public List<KardexItemResponse> kardex(Long productoId, Long clienteId, int pagina, int tamano) {
		MapSqlParameterSource params = new MapSqlParameterSource()
				.addValue("limite", tamano)
				.addValue("desplazamiento", (long) pagina * tamano);
		String filtro = filtro(productoId, clienteId, params);
		return jdbc.query("""
				SELECT m.id, m.fecha_movimiento, m.tipo_movimiento, p.codigo_sku, p.nombre AS producto,
				       m.cantidad, m.motivo, c.codigo_cliente, c.nombre AS cliente,
				       u.username, u.nombre AS usuario_nombre,
				       m.fecha_proxima_recompra, m.alerta_recompra_atendida
				FROM movimientos_inventario m
				JOIN productos p ON p.id = m.producto_id
				JOIN usuarios  u ON u.id = m.usuario_id
				LEFT JOIN clientes c ON c.id = m.cliente_id
				""" + filtro + """
				ORDER BY m.fecha_movimiento DESC, m.id DESC
				LIMIT :limite OFFSET :desplazamiento
				""", params, (rs, n) -> new KardexItemResponse(
				rs.getLong("id"),
				enHonduras(rs.getObject("fecha_movimiento", OffsetDateTime.class)),
				TipoMovimiento.valueOf(rs.getString("tipo_movimiento")),
				rs.getString("codigo_sku"),
				rs.getString("producto"),
				rs.getInt("cantidad"),
				rs.getString("motivo"),
				rs.getString("codigo_cliente"),
				rs.getString("cliente"),
				rs.getString("username"),
				rs.getString("usuario_nombre"),
				rs.getObject("fecha_proxima_recompra", LocalDate.class),
				rs.getBoolean("alerta_recompra_atendida")));
	}

	public long contarKardex(Long productoId, Long clienteId) {
		MapSqlParameterSource params = new MapSqlParameterSource();
		String filtro = filtro(productoId, clienteId, params);
		Long total = jdbc.queryForObject("SELECT count(*) FROM movimientos_inventario m " + filtro, params, Long.class);
		return total == null ? 0 : total;
	}

	/**
	 * Open repurchase reminders due on or before {@code hasta} (overdue ones
	 * included), for active customers, most urgent first.
	 */
	public List<RecompraFila> recomprasPendientes(LocalDate hasta) {
		return jdbc.query("""
				SELECT m.id AS movimiento_id, c.id AS cliente_id, c.codigo_cliente, c.nombre AS cliente,
				       c.telefono, c.tipo_cliente, p.id AS producto_id, p.codigo_sku, p.nombre AS producto,
				       p.presentacion, m.cantidad, m.fecha_movimiento, m.fecha_proxima_recompra
				FROM movimientos_inventario m
				JOIN clientes  c ON c.id = m.cliente_id
				JOIN productos p ON p.id = m.producto_id
				WHERE m.alerta_recompra_atendida = FALSE
				  AND m.fecha_proxima_recompra IS NOT NULL
				  AND m.fecha_proxima_recompra <= :hasta
				  AND c.activo = TRUE
				ORDER BY m.fecha_proxima_recompra, c.nombre, m.id
				""", new MapSqlParameterSource("hasta", hasta), InventarioConsultas::recompraFila);
	}

	/**
	 * Sales per customer between two Honduras dates, both included; the row with
	 * a null customer counts the sales without one. A sale of several products
	 * is saved in one transaction, so its lines share the same moment and user
	 * and count once.
	 * A manual exit ("Ajuste manual", breakage or a wrong count) is not a sale.
	 */
	public List<ClienteVentas> ventasPorCliente(LocalDate desde, LocalDate hasta) {
		MapSqlParameterSource params = new MapSqlParameterSource()
				.addValue("inicio", desde.atStartOfDay(HONDURAS).toOffsetDateTime())
				.addValue("fin", hasta.plusDays(1).atStartOfDay(HONDURAS).toOffsetDateTime());
		return jdbc.query("""
				SELECT c.id, c.codigo_cliente, c.nombre,
				       count(DISTINCT (m.fecha_movimiento, m.usuario_id)) AS ventas
				FROM movimientos_inventario m
				LEFT JOIN clientes c ON c.id = m.cliente_id
				WHERE m.tipo_movimiento = 'SALIDA'
				  AND (m.motivo IS NULL OR (m.motivo <> 'Ajuste manual' AND m.motivo NOT LIKE 'Ajuste manual:%'))
				  AND m.fecha_movimiento >= :inicio
				  AND m.fecha_movimiento < :fin
				GROUP BY c.id, c.codigo_cliente, c.nombre
				ORDER BY ventas DESC, c.nombre, c.id
				""", params, (rs, n) -> new ClienteVentas(
				rs.getObject("id", Long.class),
				rs.getString("codigo_cliente"),
				rs.getString("nombre"),
				rs.getLong("ventas")));
	}

	/** Raw reminder row; the service adds the day counts and status. */
	public record RecompraFila(Long movimientoId, Long clienteId, String codigoCliente, String cliente,
			String telefono, String tipoCliente, Long productoId, String codigoSku, String producto,
			String presentacion, int cantidad, LocalDate fechaCompra, LocalDate fechaProximaRecompra) {
	}

	private static RecompraFila recompraFila(ResultSet rs, int n) throws SQLException {
		return new RecompraFila(
				rs.getLong("movimiento_id"),
				rs.getLong("cliente_id"),
				rs.getString("codigo_cliente"),
				rs.getString("cliente"),
				rs.getString("telefono"),
				rs.getString("tipo_cliente"),
				rs.getLong("producto_id"),
				rs.getString("codigo_sku"),
				rs.getString("producto"),
				rs.getString("presentacion"),
				rs.getInt("cantidad"),
				enHonduras(rs.getObject("fecha_movimiento", OffsetDateTime.class)).toLocalDate(),
				rs.getObject("fecha_proxima_recompra", LocalDate.class));
	}

	/** WHERE clause for the optional product and customer filters ("" when there are none). */
	private static String filtro(Long productoId, Long clienteId, MapSqlParameterSource params) {
		List<String> condiciones = new ArrayList<>();
		if (productoId != null) {
			params.addValue("productoId", productoId);
			condiciones.add("m.producto_id = :productoId");
		}
		if (clienteId != null) {
			params.addValue("clienteId", clienteId);
			condiciones.add("m.cliente_id = :clienteId");
		}
		return condiciones.isEmpty() ? "" : "WHERE " + String.join(" AND ", condiciones) + "\n";
	}

	/** The driver returns timestamps in UTC; the API always shows Honduras time. */
	private static OffsetDateTime enHonduras(OffsetDateTime momento) {
		return momento.atZoneSameInstant(HONDURAS).toOffsetDateTime();
	}

}
