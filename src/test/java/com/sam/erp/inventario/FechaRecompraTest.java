package com.sam.erp.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.sam.erp.clientes.Cliente;
import com.sam.erp.clientes.ClienteRepository;
import com.sam.erp.clientes.TipoCliente;
import com.sam.erp.inventario.dto.MovimientoResponse;
import com.sam.erp.inventario.dto.RegistrarMovimientoRequest;
import com.sam.erp.usuarios.Rol;
import com.sam.erp.usuarios.Usuario;
import com.sam.erp.usuarios.UsuarioRepository;

/**
 * Task 3.5, rule 1 + rule 4: the repurchase date is counted from the sale's date
 * in Honduras, never from UTC or Spain's date. Plain unit test (Mockito, no
 * database), so it can try any instant.
 */
class FechaRecompraTest {

	private static final ZoneId HONDURAS = ZoneId.of("America/Tegucigalpa");

	private final ProductoRepository productoRepository = mock(ProductoRepository.class);
	private final MovimientoRepository movimientoRepository = mock(MovimientoRepository.class);
	private final UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
	private final ClienteRepository clienteRepository = mock(ClienteRepository.class);

	/**
	 * @param instanteUtc  moment of the sale, in UTC
	 * @param ciclo        customer's repurchase cycle in days
	 * @param esperada     expected repurchase date
	 */
	@ParameterizedTest(name = "venta {0} (UTC), ciclo {1} días -> {2}")
	@CsvSource({
			// 15 Dec 23:30 Honduras = 16 Dec 05:30 UTC = 16 Dec 06:30 Spain -> counts from the 15th
			"2026-12-16T05:30:00Z, 30, 2027-01-14",
			// one minute before midnight in Honduras: still 30 Dec
			"2026-12-31T05:59:00Z, 30, 2027-01-29",
			// midnight in Honduras: now it is 31 Dec
			"2026-12-31T06:00:00Z, 30, 2027-01-30",
			// New Year's Eve 23:59 in Honduras is already 1 Jan in UTC: still counts from 31 Dec
			"2027-01-01T05:59:00Z, 15, 2027-01-15",
			// leap year: 1 Feb 2028 + 30 days crosses 29 Feb
			"2028-02-01T18:00:00Z, 30, 2028-03-02",
			// 45-day cycle
			"2026-11-05T15:00:00Z, 45, 2026-12-20"
	})
	void repurchaseDateIsHondurasSaleDatePlusTheCycle(String instanteUtc, int ciclo, LocalDate esperada) {
		InventarioService servicio = servicioEn(Instant.parse(instanteUtc));
		prepararVenta(ciclo);

		MovimientoResponse venta = servicio.registrarMovimiento(
				new RegistrarMovimientoRequest(1L, 7L, TipoMovimiento.SALIDA, 2, "Venta"), "maria");

		assertThat(venta.fechaProximaRecompra()).isEqualTo(esperada);
		verify(movimientoRepository).cerrarAlertasPendientes(7L, 1L);
	}

	@Test
	void saleWithoutCustomerHasNoReminderAndClosesNothing() {
		InventarioService servicio = servicioEn(Instant.parse("2026-12-16T05:30:00Z"));
		prepararVenta(30);

		MovimientoResponse venta = servicio.registrarMovimiento(
				new RegistrarMovimientoRequest(1L, null, TipoMovimiento.SALIDA, 2, "Venta de mostrador"), "maria");

		assertThat(venta.fechaProximaRecompra()).isNull();
		verify(movimientoRepository, never()).cerrarAlertasPendientes(any(), any());
	}

	// --- helpers -------------------------------------------------------------------

	private InventarioService servicioEn(Instant ahora) {
		return new InventarioService(productoRepository, movimientoRepository, usuarioRepository, clienteRepository,
				mock(InventarioConsultas.class), Clock.fixed(ahora, HONDURAS), 5);
	}

	/** Product 1 with 10 in stock, user maria, customer 7 with the given cycle. */
	private void prepararVenta(int ciclo) {
		Producto producto = new Producto("Jabón líquido", "Caja", 5);
		ReflectionTestUtils.setField(producto, "id", 1L);
		ReflectionTestUtils.setField(producto, "codigoSku", "PROD-0001");
		producto.sumarStock(10);

		when(usuarioRepository.findByUsername("maria"))
				.thenReturn(Optional.of(new Usuario("María", "maria", "{noop}x", Rol.USER)));
		when(productoRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(producto));
		Cliente cliente = new Cliente("Juan Pérez", null, TipoCliente.DETALLE, ciclo, null, null);
		ReflectionTestUtils.setField(cliente, "id", 7L);
		when(clienteRepository.findById(7L)).thenReturn(Optional.of(cliente));
		when(movimientoRepository.saveAndFlush(any(MovimientoInventario.class)))
				.thenAnswer(invocacion -> invocacion.getArgument(0));
	}

}
