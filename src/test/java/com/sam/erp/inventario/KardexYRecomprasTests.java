package com.sam.erp.inventario;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.sam.erp.TestcontainersConfiguration;
import com.sam.erp.usuarios.Rol;
import com.sam.erp.usuarios.Usuario;
import com.sam.erp.usuarios.UsuarioRepository;

/**
 * Kardex history and "Clientes por contactar" (task 3.4). Today is pinned to
 * 15 Dec 2026 (Honduras) by the same fixed clock as {@link MovimientoControllerTests}.
 */
@Import({ TestcontainersConfiguration.class, MovimientoControllerTests.RelojFijo.class })
@SpringBootTest
@AutoConfigureMockMvc
class KardexYRecomprasTests {

	private static final String PASSWORD = "clave-de-prueba-123";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private String tokenMaria;

	/**
	 * Movements are inserted with SQL to place them at chosen past dates. Ids
	 * follow insertion order (1..7); dates are Honduras time.
	 */
	@BeforeEach
	void prepararDatos() throws Exception {
		jdbcTemplate.execute(
				"TRUNCATE movimientos_inventario, productos, clientes, usuarios RESTART IDENTITY CASCADE");
		usuarioRepository.save(new Usuario("María", "maria", passwordEncoder.encode(PASSWORD), Rol.USER));    // 1
		usuarioRepository.save(new Usuario("Carlos", "carlos", passwordEncoder.encode(PASSWORD), Rol.ADMIN)); // 2
		jdbcTemplate.update("""
				INSERT INTO productos (nombre, presentacion, stock_actual) VALUES
				  ('Jabón líquido', 'Caja', 50), ('Cloro', 'Galón', 50)
				""");
		jdbcTemplate.update("""
				INSERT INTO clientes (nombre, telefono, tipo_cliente, frecuencia_recompra_dias, activo) VALUES
				  ('Juan Pérez', '+504 9000-0001', 'DETALLE',   30, true),    -- CLI-0001
				  ('Pulpería',   '+504 9000-0002', 'MAYORISTA', 15, true),    -- CLI-0002
				  ('Hotel',      '+504 9000-0003', 'MAYORISTA', 45, true),    -- CLI-0003
				  ('Inactivo',   NULL,             'DETALLE',   30, false)    -- CLI-0004
				""");
		jdbcTemplate.update("""
				INSERT INTO movimientos_inventario
				  (producto_id, cliente_id, usuario_id, tipo_movimiento, cantidad, motivo,
				   fecha_proxima_recompra, alerta_recompra_atendida, fecha_movimiento) VALUES
				  -- 1: stock in, no customer
				  (1, NULL, 2, 'ENTRADA', 50, 'Compra', NULL,         false, '2026-11-01 10:00-06'),
				  -- 2: Juan, due 10 Dec -> overdue 5 days (bought 22:00 on the 10th Honduras = 11th UTC)
				  (1, 1,    1, 'SALIDA',   2, 'Venta',  '2026-12-10', false, '2026-11-10 22:00-06'),
				  -- 3: Pulpería, due today
				  (2, 2,    1, 'SALIDA',   1, 'Venta',  '2026-12-15', false, '2026-11-30 09:00-06'),
				  -- 4: Hotel, due in exactly 5 days (edge of the window)
				  (1, 3,    1, 'SALIDA',   3, 'Venta',  '2026-12-20', false, '2026-11-05 09:00-06'),
				  -- 5: Juan, due in 6 days -> outside the window
				  (2, 1,    1, 'SALIDA',   1, 'Venta',  '2026-12-21', false, '2026-11-21 09:00-06'),
				  -- 6: Hotel, overdue but already attended
				  (2, 3,    1, 'SALIDA',   1, 'Venta',  '2026-12-01', true,  '2026-11-25 09:00-06'),
				  -- 7: inactive customer, overdue
				  (1, 4,    1, 'SALIDA',   1, 'Venta',  '2026-12-01', false, '2026-12-01 09:00-06')
				""");
		tokenMaria = bearer("maria");
	}

	// --- GET /api/inventario/recompras-pendientes ------------------------------------

	@Test
	void dashboardShowsOverdueTodayAndNextFiveDaysMostUrgentFirst() throws Exception {
		get("/api/inventario/recompras-pendientes")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].movimientoId", contains(2, 3, 4)))
				.andExpect(jsonPath("$[*].estado", contains("VENCIDA", "HOY", "PROXIMA")))
				.andExpect(jsonPath("$[*].diasRestantes", contains(-5, 0, 5)));
	}

	@Test
	void dashboardRowHasWhatTheOwnerNeedsToCall() throws Exception {
		get("/api/inventario/recompras-pendientes")
				.andExpect(jsonPath("$[0].codigoCliente").value("CLI-0001"))
				.andExpect(jsonPath("$[0].cliente").value("Juan Pérez"))
				.andExpect(jsonPath("$[0].telefono").value("+504 9000-0001"))
				.andExpect(jsonPath("$[0].codigoSku").value("PROD-0001"))
				.andExpect(jsonPath("$[0].producto").value("Jabón líquido"))
				.andExpect(jsonPath("$[0].cantidad").value(2))
				.andExpect(jsonPath("$[0].fechaCompra").value("2026-11-10"))     // Honduras date, not the UTC 11th
				.andExpect(jsonPath("$[0].diasDesdeCompra").value(35))
				.andExpect(jsonPath("$[0].fechaProximaRecompra").value("2026-12-10"));
	}

	// --- PATCH /api/inventario/recompras/{id}/atender --------------------------------

	@Test
	void markingAsContactedRemovesItFromTheDashboard() throws Exception {
		atender(2).andExpect(status().isNoContent());

		get("/api/inventario/recompras-pendientes")
				.andExpect(jsonPath("$[*].movimientoId", contains(3, 4)));

		atender(2).andExpect(status().isNoContent());   // again: nothing changes, no error
	}

	@Test
	void onlyRemindersCanBeAttended() throws Exception {
		atender(1).andExpect(status().isBadRequest());      // an ENTRADA has no reminder
		atender(999).andExpect(status().isNotFound());
	}

	// --- GET /api/inventario/movimientos ----------------------------------------------

	@Test
	void kardexIsPagedNewestFirst() throws Exception {
		get("/api/inventario/movimientos?pagina=0&tamano=3")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].id", contains(7, 3, 6)))
				.andExpect(jsonPath("$.totalElementos").value(7))
				.andExpect(jsonPath("$.totalPaginas").value(3))
				.andExpect(jsonPath("$.pagina").value(0))
				.andExpect(jsonPath("$.tamano").value(3));

		get("/api/inventario/movimientos?pagina=2&tamano=3")
				.andExpect(jsonPath("$.contenido[*].id", contains(1)));
	}

	@Test
	void kardexLineShowsProductCustomerUserAndHondurasTime() throws Exception {
		get("/api/inventario/movimientos?productoId=1&tamano=100")
				.andExpect(jsonPath("$.totalElementos").value(4))
				.andExpect(jsonPath("$.contenido", hasSize(4)))
				// newest-first, product 1: ids 7, 2, 4, 1
				.andExpect(jsonPath("$.contenido[1].id").value(2))
				.andExpect(jsonPath("$.contenido[1].fechaMovimiento").value("2026-11-10T22:00:00-06:00"))
				.andExpect(jsonPath("$.contenido[1].tipoMovimiento").value("SALIDA"))
				.andExpect(jsonPath("$.contenido[1].codigoSku").value("PROD-0001"))
				.andExpect(jsonPath("$.contenido[1].codigoCliente").value("CLI-0001"))
				.andExpect(jsonPath("$.contenido[1].cliente").value("Juan Pérez"))
				.andExpect(jsonPath("$.contenido[1].registradoPor").value("maria"))
				.andExpect(jsonPath("$.contenido[1].registradoPorNombre").value("María"))
				// the stock entry has no customer and was recorded by carlos
				.andExpect(jsonPath("$.contenido[3].tipoMovimiento").value("ENTRADA"))
				.andExpect(jsonPath("$.contenido[3].cliente").value(nullValue()))
				.andExpect(jsonPath("$.contenido[3].registradoPor").value("carlos"));
	}

	@Test
	void customerFilterGivesThatCustomersPurchaseHistoryNewestFirst() throws Exception {
		// Juan (CLI-0001) bought twice: id 5 (21 Nov) and id 2 (10 Nov)
		get("/api/inventario/movimientos?clienteId=1&tamano=100")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElementos").value(2))
				.andExpect(jsonPath("$.contenido[*].id", contains(5, 2)))
				.andExpect(jsonPath("$.contenido[*].codigoCliente", contains("CLI-0001", "CLI-0001")))
				.andExpect(jsonPath("$.contenido[0].producto").value("Cloro"));

		// both filters together: Juan's purchases of the soap only
		get("/api/inventario/movimientos?clienteId=1&productoId=1")
				.andExpect(jsonPath("$.totalElementos").value(1))
				.andExpect(jsonPath("$.contenido[*].id", contains(2)));

		// an inactive customer's history is still there (the kardex is permanent)
		get("/api/inventario/movimientos?clienteId=4")
				.andExpect(jsonPath("$.contenido[*].id", contains(7)));

		// a customer who never bought: empty page, not an error
		get("/api/inventario/movimientos?clienteId=99")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElementos").value(0))
				.andExpect(jsonPath("$.contenido", hasSize(0)));
	}

	@Test
	void badPagingGets400() throws Exception {
		get("/api/inventario/movimientos?tamano=101").andExpect(status().isBadRequest());
		get("/api/inventario/movimientos?tamano=0").andExpect(status().isBadRequest());
		get("/api/inventario/movimientos?pagina=-1").andExpect(status().isBadRequest());
	}

	// --- helpers -------------------------------------------------------------------

	private ResultActions get(String url) throws Exception {
		return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url)
				.header(HttpHeaders.AUTHORIZATION, tokenMaria));
	}

	private ResultActions atender(long movimientoId) throws Exception {
		return mvc.perform(patch("/api/inventario/recompras/{id}/atender", movimientoId)
				.header(HttpHeaders.AUTHORIZATION, tokenMaria));
	}

	private String bearer(String username) throws Exception {
		String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return "Bearer " + JsonPath.read(body, "$.token");
	}

}
