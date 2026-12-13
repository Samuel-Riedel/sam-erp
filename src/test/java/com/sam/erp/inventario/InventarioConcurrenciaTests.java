package com.sam.erp.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.sam.erp.TestcontainersConfiguration;
import com.sam.erp.inventario.dto.RegistrarMovimientoRequest;

/**
 * Task 3.5: the inventory invariants under real concurrency, against a real
 * PostgreSQL 16 (Testcontainers). Each "phone" is a thread calling
 * InventarioService at the same instant (released together by a latch).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class InventarioConcurrenciaTests {

	private static final int TELEFONOS = 20;

	@Autowired
	private InventarioService inventarioService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	/** usuario ids 1..3 = maria, rosa, carlos; producto 1; clientes 1 (30 days) and 2 (15 days). */
	@BeforeEach
	void prepararDatos() {
		vaciarTablas();
		jdbcTemplate.update("""
				INSERT INTO usuarios (nombre, username, password_hash, rol) VALUES
				  ('María', 'maria', '{noop}x', 'USER'),
				  ('Rosa', 'rosa', '{noop}x', 'USER'),
				  ('Carlos', 'carlos', '{noop}x', 'ADMIN')
				""");
		jdbcTemplate.update("INSERT INTO productos (nombre, presentacion, stock_minimo) VALUES ('Jabón líquido', 'Caja', 5)");
		jdbcTemplate.update("""
				INSERT INTO clientes (nombre, tipo_cliente, frecuencia_recompra_dias) VALUES
				  ('Juan Pérez', 'DETALLE', 30), ('Pulpería', 'MAYORISTA', 15)
				""");
	}

	/** Leaves the shared test database empty for the other test classes. */
	@AfterEach
	void vaciarTablas() {
		jdbcTemplate.execute(
				"TRUNCATE movimientos_inventario, productos, clientes, usuarios RESTART IDENTITY CASCADE");
	}

	// --- Rule 2: stock never goes negative ----------------------------------------------

	@Test
	void twentySimultaneousSalesOfOneUnitWithTenInStockSellExactlyTen() throws Exception {
		registrar("carlos", entrada(10));

		Resultado r = aLaVez(TELEFONOS, i -> registrar(i % 2 == 0 ? "maria" : "rosa", salida(1, null)));

		assertThat(r.exitos()).isEqualTo(10);
		assertThat(r.fallos()).hasSize(10).allMatch(e -> e instanceof InsufficientStockException);
		assertThat(stock()).isZero();
		assertThat(contar("SELECT count(*) FROM movimientos_inventario WHERE tipo_movimiento = 'SALIDA'"))
				.isEqualTo(10);
		assertThat(stock()).isEqualTo(saldoDelKardex());
	}

	@Test
	void simultaneousSalesOfThreeWithTenInStockSellThreeAndLeaveOne() throws Exception {
		registrar("carlos", entrada(10));

		Resultado r = aLaVez(TELEFONOS, i -> registrar("maria", salida(3, null)));

		assertThat(r.exitos()).isEqualTo(3);
		assertThat(stock()).isEqualTo(1);
		assertThat(stock()).isEqualTo(saldoDelKardex());
	}

	@Test
	void mixedSimultaneousEntriesAndSalesKeepStockEqualToTheKardex() throws Exception {
		registrar("carlos", entrada(5));

		// even phones bring in 4 units, odd phones try to sell 3
		Resultado r = aLaVez(TELEFONOS, i -> i % 2 == 0 ? registrar("carlos", entrada(4)) : registrar("maria", salida(3, null)));

		assertThat(r.fallos()).allMatch(e -> e instanceof InsufficientStockException);
		assertThat(stock()).isGreaterThanOrEqualTo(0);
		assertThat(stock()).isEqualTo(saldoDelKardex());
		assertThat(stock()).isEqualTo(5 + 10 * 4 - 3 * contar(
				"SELECT count(*) FROM movimientos_inventario WHERE tipo_movimiento = 'SALIDA'"));
	}

	@Test
	void databaseRefusesNegativeStockEvenIfTheJavaCheckWereBypassed() {
		// second layer of rule 2: CHECK (stock_actual >= 0)
		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE productos SET stock_actual = -1 WHERE id = 1"))
				.isInstanceOf(DataAccessException.class)
				.hasStackTraceContaining("ck_productos_stock_actual");
	}

	// --- Rule 3: every movement is signed and permanent ------------------------------------

	@Test
	void everyMovementIsSignedByTheUserWhoRecordedIt() throws Exception {
		registrar("carlos", entrada(100));

		aLaVez(TELEFONOS, i -> registrar(i % 2 == 0 ? "maria" : "rosa", salida(1, null)));

		assertThat(jdbcTemplate.queryForList("""
				SELECT u.username || ':' || count(*) FROM movimientos_inventario m
				JOIN usuarios u ON u.id = m.usuario_id
				GROUP BY u.username ORDER BY u.username
				""", String.class)).containsExactly("carlos:1", "maria:10", "rosa:10");
	}

	@Test
	void kardexLinesCannotBeEditedOrDeletedAndTheirProductCannotBeDeleted() throws Exception {
		registrar("carlos", entrada(10));

		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE movimientos_inventario SET cantidad = 999"))
				.hasStackTraceContaining("El kardex es inmutable");
		assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM movimientos_inventario"))
				.hasStackTraceContaining("El kardex es inmutable");
		assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM productos WHERE id = 1"))
				.hasStackTraceContaining("fk_movimientos_producto");

		assertThat(contar("SELECT count(*) FROM movimientos_inventario WHERE cantidad = 10")).isEqualTo(1);
	}

	@Test
	void aRejectedSaleLeavesNoTrace() {
		registrar("carlos", entrada(2));

		assertThatThrownBy(() -> registrar("maria", salida(3, 1L))).isInstanceOf(InsufficientStockException.class);

		assertThat(stock()).isEqualTo(2);
		assertThat(contar("SELECT count(*) FROM movimientos_inventario")).isEqualTo(1);
	}

	// --- Rule 4: one open reminder per customer and product --------------------------------

	@Test
	void simultaneousSalesToTheSameCustomerLeaveOnlyOneOpenReminder() throws Exception {
		registrar("carlos", entrada(100));

		Resultado r = aLaVez(10, i -> registrar("maria", salida(1, 1L)));

		assertThat(r.fallos()).isEmpty();
		assertThat(contar("""
				SELECT count(*) FROM movimientos_inventario
				WHERE cliente_id = 1 AND alerta_recompra_atendida = FALSE AND fecha_proxima_recompra IS NOT NULL
				""")).isEqualTo(1);
		assertThat(contar("SELECT count(*) FROM movimientos_inventario WHERE cliente_id = 1 AND alerta_recompra_atendida"))
				.isEqualTo(9);
	}

	@Test
	void earlyRepurchaseReplacesTheReminderAndOtherCustomersKeepTheirs() {
		registrar("carlos", entrada(100));
		registrar("maria", salida(2, 1L));   // Juan
		registrar("maria", salida(2, 2L));   // Pulpería

		registrar("rosa", salida(1, 1L));    // Juan buys again before his date

		assertThat(jdbcTemplate.queryForList("""
				SELECT cliente_id FROM movimientos_inventario
				WHERE alerta_recompra_atendida = FALSE AND fecha_proxima_recompra IS NOT NULL
				ORDER BY cliente_id
				""", Long.class)).containsExactly(1L, 2L);
		// Juan's open reminder is the newest sale (rosa's), not the first one
		assertThat(jdbcTemplate.queryForObject("""
				SELECT u.username FROM movimientos_inventario m JOIN usuarios u ON u.id = m.usuario_id
				WHERE m.cliente_id = 1 AND NOT m.alerta_recompra_atendida
				""", String.class)).isEqualTo("rosa");
	}

	// --- helpers -------------------------------------------------------------------

	private Object registrar(String username, RegistrarMovimientoRequest request) {
		return inventarioService.registrarMovimiento(request, username);
	}

	private static RegistrarMovimientoRequest entrada(int cantidad) {
		return new RegistrarMovimientoRequest(1L, null, TipoMovimiento.ENTRADA, cantidad, "Compra");
	}

	private static RegistrarMovimientoRequest salida(int cantidad, Long clienteId) {
		return new RegistrarMovimientoRequest(1L, clienteId, TipoMovimiento.SALIDA, cantidad, "Venta");
	}

	private int stock() {
		return contar("SELECT stock_actual FROM productos WHERE id = 1");
	}

	/** Entries minus exits, computed only from the kardex. */
	private int saldoDelKardex() {
		return contar("""
				SELECT coalesce(sum(CASE WHEN tipo_movimiento = 'ENTRADA' THEN cantidad ELSE -cantidad END), 0)
				FROM movimientos_inventario WHERE producto_id = 1
				""");
	}

	private int contar(String sql) {
		Integer valor = jdbcTemplate.queryForObject(sql, Integer.class);
		return valor == null ? 0 : valor;
	}

	/** What happened when the phones ran. */
	private record Resultado(int exitos, List<Throwable> fallos) {
	}

	@FunctionalInterface
	private interface Accion {

		Object ejecutar(int telefono) throws Exception;

	}

	/** Runs {@code accion} on n threads released at the same instant; collects successes and failures. */
	private static Resultado aLaVez(int n, Accion accion) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(n);
		CountDownLatch salida = new CountDownLatch(1);
		try {
			List<Future<Object>> futuros = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				int telefono = i;
				Callable<Object> tarea = () -> {
					salida.await();
					return accion.ejecutar(telefono);
				};
				futuros.add(pool.submit(tarea));
			}
			salida.countDown();

			int exitos = 0;
			List<Throwable> fallos = new ArrayList<>();
			for (Future<Object> futuro : futuros) {
				try {
					futuro.get(60, TimeUnit.SECONDS);
					exitos++;
				}
				catch (java.util.concurrent.ExecutionException ex) {
					fallos.add(ex.getCause());
				}
			}
			return new Resultado(exitos, fallos);
		}
		finally {
			pool.shutdownNow();
		}
	}

}
