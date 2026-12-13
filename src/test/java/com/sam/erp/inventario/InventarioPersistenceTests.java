package com.sam.erp.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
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
import org.springframework.transaction.support.TransactionTemplate;

import com.sam.erp.TestcontainersConfiguration;
import com.sam.erp.clientes.Cliente;
import com.sam.erp.clientes.ClienteRepository;
import com.sam.erp.clientes.TipoCliente;
import com.sam.erp.usuarios.Rol;
import com.sam.erp.usuarios.Usuario;
import com.sam.erp.usuarios.UsuarioRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class InventarioPersistenceTests {

	@Autowired
	private ClienteRepository clienteRepository;

	@Autowired
	private ProductoRepository productoRepository;

	@Autowired
	private MovimientoRepository movimientoRepository;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	/**
	 * The kardex rejects DELETE (trigger), so tables are emptied with TRUNCATE,
	 * which row triggers do not see. Restarting ids keeps codes predictable.
	 */
	@BeforeEach
	@AfterEach
	void vaciarTablas() {
		jdbcTemplate.execute(
				"TRUNCATE movimientos_inventario, productos, clientes, usuarios RESTART IDENTITY CASCADE");
	}

	@Test
	void newProductGetsItsSkuAndCreationTimeFromTheDatabase() {
		Producto producto = productoRepository.save(new Producto("Cloro líquido", "Galón 3.78 L", 10));

		assertThat(producto.getCodigoSku()).isEqualTo("PROD-0001");
		assertThat(producto.getCreadoEn()).isNotNull();
		assertThat(producto.getStockActual()).isZero();
		assertThat(producto.isStockBajo()).isTrue();
		assertThat(productoRepository.findByCodigoSku("PROD-0001")).isPresent();
	}

	@Test
	void movementIsStoredWithItsProductUserAndDatabaseTimestamp() {
		Producto producto = productoRepository.save(new Producto("Cloro líquido", "Galón 3.78 L", 10));
		Usuario usuario = usuarioRepository.save(new Usuario("María", "maria", "{noop}x", Rol.USER));

		MovimientoInventario guardado = movimientoRepository.save(new MovimientoInventario(
				producto, null, usuario, TipoMovimiento.ENTRADA, 40, "Compra a proveedor", null));

		MovimientoInventario leido = transactionTemplate.execute(status -> {
			MovimientoInventario m = movimientoRepository.findById(guardado.getId()).orElseThrow();
			m.getProducto().getCodigoSku(); // load lazy associations inside the transaction
			m.getUsuario().getUsername();
			return m;
		});
		assertThat(leido.getProducto().getCodigoSku()).isEqualTo("PROD-0001");
		assertThat(leido.getUsuario().getUsername()).isEqualTo("maria");
		assertThat(leido.getTipoMovimiento()).isEqualTo(TipoMovimiento.ENTRADA);
		assertThat(leido.getCantidad()).isEqualTo(40);
		assertThat(leido.getFechaMovimiento()).isNotNull();
		assertThat(leido.isAlertaRecompraAtendida()).isFalse();
	}

	@Test
	void repurchaseAlertCanBeClosedButTheMovementCannotBeDeleted() {
		Producto producto = productoRepository.save(new Producto("Cloro líquido", "Galón 3.78 L", 10));
		Usuario usuario = usuarioRepository.save(new Usuario("María", "maria", "{noop}x", Rol.USER));
		Cliente cliente = clienteRepository.save(new Cliente("Juan", null, TipoCliente.DETALLE, null, null, null));
		MovimientoInventario venta = movimientoRepository.save(new MovimientoInventario(producto, cliente,
				usuario, TipoMovimiento.SALIDA, 2, "Venta", LocalDate.now().plusDays(30)));

		// the only allowed change: close the reminder
		transactionTemplate.executeWithoutResult(status ->
				movimientoRepository.findById(venta.getId()).orElseThrow().marcarAlertaAtendida());
		assertThat(movimientoRepository.findById(venta.getId()).orElseThrow().isAlertaRecompraAtendida()).isTrue();

		// the kardex is permanent: the database trigger refuses the delete
		assertThatThrownBy(() -> movimientoRepository.deleteById(venta.getId()))
				.isInstanceOf(DataAccessException.class)
				.hasStackTraceContaining("El kardex es inmutable");
		assertThat(movimientoRepository.count()).isEqualTo(1);
	}

	@Test
	void lockedProductMakesASecondLockerWaitButNotAPlainReader() throws Exception {
		Long id = productoRepository.save(new Producto("Cloro líquido", "Galón 3.78 L", 10)).getId();
		CountDownLatch bloqueado = new CountDownLatch(1);
		long retencionMs = 1500;

		ExecutorService hilo = Executors.newSingleThreadExecutor();
		try {
			// "Phone 1" locks the product and keeps the transaction open for 1.5 s
			Future<?> telefono1 = hilo.submit(() -> transactionTemplate.executeWithoutResult(status -> {
				productoRepository.findByIdForUpdate(id).orElseThrow();
				bloqueado.countDown();
				dormir(retencionMs);
			}));
			assertThat(bloqueado.await(10, TimeUnit.SECONDS)).isTrue();

			// a plain read is not blocked
			long t0 = System.nanoTime();
			productoRepository.findById(id).orElseThrow();
			assertThat(Duration.ofNanos(System.nanoTime() - t0)).isLessThan(Duration.ofMillis(500));

			// "Phone 2" also wants to change stock: it must wait until phone 1 commits
			long t1 = System.nanoTime();
			transactionTemplate.executeWithoutResult(status -> productoRepository.findByIdForUpdate(id).orElseThrow());
			assertThat(Duration.ofNanos(System.nanoTime() - t1)).isGreaterThan(Duration.ofMillis(1000));

			telefono1.get(10, TimeUnit.SECONDS);
		}
		finally {
			hilo.shutdownNow();
		}
	}

	private static void dormir(long ms) {
		try {
			Thread.sleep(ms);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

}
