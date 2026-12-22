package com.sam.erp.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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
 * Several products in one go (POST /api/inventario/pedidos): Kike's request of
 * 2026-12-18 to sell or receive many products at once instead of one by one.
 * Same clock as {@link MovimientoControllerTests}: 15 Dec 2026, 23:30 in Honduras.
 */
@Import({ TestcontainersConfiguration.class, PedidoControllerTests.RelojFijo.class })
@SpringBootTest
@AutoConfigureMockMvc
class PedidoControllerTests {

	private static final String PASSWORD = "clave-de-prueba-123";

	/** 2026-12-15 23:30 in Honduras = 2026-12-16 05:30 UTC. */
	static final Instant AHORA = Instant.parse("2026-12-16T05:30:00Z");

	@TestConfiguration(proxyBeanMethods = false)
	static class RelojFijo {

		@Bean
		@Primary
		Clock relojFijo() {
			return Clock.fixed(AHORA, ZoneId.of("America/Tegucigalpa"));
		}

	}

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private String tokenMaria;

	@BeforeEach
	void prepararDatos() throws Exception {
		jdbcTemplate.execute(
				"TRUNCATE movimientos_inventario, productos, clientes, usuarios RESTART IDENTITY CASCADE");
		jdbcTemplate.update("""
				INSERT INTO productos (nombre, presentacion, stock_minimo, activo) VALUES
				  ('Jabón líquido', 'Caja', 5, true),       -- id 1, stock 0
				  ('Producto retirado', 'Caja', 5, false),  -- id 2, inactive
				  ('Desengrasante', 'Galón', 2, true),      -- id 3, stock 0
				  ('Cloro', 'Galón', 2, true)               -- id 4, stock 0
				""");
		jdbcTemplate.update("""
				INSERT INTO clientes (nombre, tipo_cliente, frecuencia_recompra_dias, activo) VALUES
				  ('Juan Pérez', 'DETALLE', 30, true),        -- id 1
				  ('Pulpería', 'MAYORISTA', 15, true),        -- id 2
				  ('Cliente antiguo', 'DETALLE', 30, false)   -- id 3, inactive
				""");
		usuarioRepository.save(new Usuario("Carlos", "carlos", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
		usuarioRepository.save(new Usuario("María", "maria", passwordEncoder.encode(PASSWORD), Rol.USER));
		tokenMaria = bearer("maria");
	}

	@Test
	void entradaOfSeveralProductsAddsEachOneAndWritesOneKardexLineEach() throws Exception {
		pedido("""
				{"tipoMovimiento":"ENTRADA","motivo":"Compra a proveedor","lineas":[
				  {"productoId":3,"cantidad":12},{"productoId":1,"cantidad":10},{"productoId":4,"cantidad":6}]}
				""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.length()").value(3))
				// answered in the order sent, not the order the rows were locked
				.andExpect(jsonPath("$[0].productoId").value(3))
				.andExpect(jsonPath("$[0].stockResultante").value(12))
				.andExpect(jsonPath("$[1].productoId").value(1))
				.andExpect(jsonPath("$[2].stockResultante").value(6))
				.andExpect(jsonPath("$[0].registradoPor").value("maria"))
				.andExpect(jsonPath("$[2].motivo").value("Compra a proveedor"));

		assertThat(stock(1)).isEqualTo(10);
		assertThat(stock(3)).isEqualTo(12);
		assertThat(stock(4)).isEqualTo(6);
		assertThat(contarMovimientos()).isEqualTo(3);
	}

	@Test
	void saleOfSeveralProductsToACustomerStartsARepurchaseCycleForEach() throws Exception {
		llenar();
		// Juan already had an open reminder for the soap: it must close
		pedido("{\"tipoMovimiento\":\"SALIDA\",\"clienteId\":1,\"lineas\":[{\"productoId\":1,\"cantidad\":1}]}")
				.andExpect(status().isCreated());

		pedido("""
				{"tipoMovimiento":"SALIDA","clienteId":1,"lineas":[
				  {"productoId":3,"cantidad":4},{"productoId":1,"cantidad":3}]}
				""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$[0].stockResultante").value(6))
				.andExpect(jsonPath("$[1].stockResultante").value(6))
				.andExpect(jsonPath("$[0].clienteId").value(1))
				.andExpect(jsonPath("$[0].fechaProximaRecompra").value("2027-01-14"))
				.andExpect(jsonPath("$[1].fechaProximaRecompra").value("2027-01-14"));

		// open reminders: one per product (soap and degreaser), the first soap one closed
		assertThat(jdbcTemplate.queryForList("""
				SELECT producto_id FROM movimientos_inventario
				WHERE alerta_recompra_atendida = FALSE AND fecha_proxima_recompra IS NOT NULL
				ORDER BY producto_id
				""", Long.class)).containsExactly(1L, 3L);
	}

	@Test
	void aNewCustomerIsSavedTogetherWithTheSaleOrNotAtAll() throws Exception {
		llenar();   // 10 of each
		String nuevo = "\"clienteNuevo\":{\"nombre\":\"Doña Sofía\",\"tipoCliente\":\"DETALLE\"}";

		pedido("{\"tipoMovimiento\":\"SALIDA\"," + nuevo + ",\"lineas\":[{\"productoId\":1,\"cantidad\":11}]}")
				.andExpect(status().isBadRequest());
		assertThat(contarSofias()).isZero();

		pedido("{\"tipoMovimiento\":\"SALIDA\"," + nuevo + ",\"lineas\":[{\"productoId\":1,\"cantidad\":2}]}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$[0].fechaProximaRecompra").value("2027-01-14"));
		assertThat(contarSofias()).isEqualTo(1);

		pedido("{\"tipoMovimiento\":\"ENTRADA\"," + nuevo + ",\"lineas\":[{\"productoId\":1,\"cantidad\":1}]}")
				.andExpect(status().isBadRequest());
		assertThat(contarSofias()).isEqualTo(1);
	}

	private int contarSofias() {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM clientes WHERE nombre = 'Doña Sofía'", Integer.class);
	}

	@Test
	void ifOneProductHasNotEnoughStockNothingAtAllIsSaved() throws Exception {
		llenar();   // 10 of each

		pedido("""
				{"tipoMovimiento":"SALIDA","clienteId":1,"lineas":[
				  {"productoId":1,"cantidad":2},{"productoId":3,"cantidad":11},{"productoId":4,"cantidad":1}]}
				""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Stock insuficiente para PROD-0003: hay 10 y se pidieron 11."));

		assertThat(stock(1)).isEqualTo(10);   // the soap line came first, but it was rolled back too
		assertThat(stock(3)).isEqualTo(10);
		assertThat(stock(4)).isEqualTo(10);
		assertThat(contarMovimientos()).isEqualTo(3);   // only the 3 ENTRADAS of llenar()
	}

	@Test
	void unknownOrInactiveProductOrCustomerRejectsTheWholeOrder() throws Exception {
		llenar();

		pedido("{\"tipoMovimiento\":\"ENTRADA\",\"lineas\":[{\"productoId\":1,\"cantidad\":1},{\"productoId\":99,\"cantidad\":1}]}")
				.andExpect(status().isNotFound());
		pedido("{\"tipoMovimiento\":\"ENTRADA\",\"lineas\":[{\"productoId\":1,\"cantidad\":1},{\"productoId\":2,\"cantidad\":1}]}")
				.andExpect(status().isBadRequest());
		pedido("{\"tipoMovimiento\":\"SALIDA\",\"clienteId\":99,\"lineas\":[{\"productoId\":1,\"cantidad\":1}]}")
				.andExpect(status().isNotFound());
		pedido("{\"tipoMovimiento\":\"SALIDA\",\"clienteId\":3,\"lineas\":[{\"productoId\":1,\"cantidad\":1}]}")
				.andExpect(status().isBadRequest());

		assertThat(stock(1)).isEqualTo(10);
		assertThat(contarMovimientos()).isEqualTo(3);
	}

	@Test
	void invalidOrdersGet400() throws Exception {
		// empty order, no type, zero or negative quantity, a line without product
		pedido("{\"tipoMovimiento\":\"ENTRADA\",\"lineas\":[]}").andExpect(status().isBadRequest());
		pedido("{\"lineas\":[{\"productoId\":1,\"cantidad\":1}]}").andExpect(status().isBadRequest());
		pedido("{\"tipoMovimiento\":\"ENTRADA\",\"lineas\":[{\"productoId\":1,\"cantidad\":0}]}")
				.andExpect(status().isBadRequest());
		pedido("{\"tipoMovimiento\":\"ENTRADA\",\"lineas\":[{\"productoId\":1,\"cantidad\":-3}]}")
				.andExpect(status().isBadRequest());
		pedido("{\"tipoMovimiento\":\"ENTRADA\",\"lineas\":[{\"cantidad\":2}]}").andExpect(status().isBadRequest());
		// the same product twice
		pedido("{\"tipoMovimiento\":\"ENTRADA\",\"lineas\":[{\"productoId\":1,\"cantidad\":1},{\"productoId\":1,\"cantidad\":2}]}")
				.andExpect(status().isBadRequest());

		assertThat(contarMovimientos()).isZero();
	}

	@Test
	void requiresLogin() throws Exception {
		mvc.perform(post("/api/inventario/pedidos").contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipoMovimiento\":\"ENTRADA\",\"lineas\":[{\"productoId\":1,\"cantidad\":1}]}"))
				.andExpect(status().isUnauthorized());
	}

	// --- helpers -------------------------------------------------------------------

	private ResultActions pedido(String json) throws Exception {
		return mvc.perform(post("/api/inventario/pedidos")
				.header(HttpHeaders.AUTHORIZATION, tokenMaria)
				.contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	/** 10 units each of products 1, 3 and 4 (three ENTRADA movements). */
	private void llenar() throws Exception {
		pedido("""
				{"tipoMovimiento":"ENTRADA","lineas":[
				  {"productoId":1,"cantidad":10},{"productoId":3,"cantidad":10},{"productoId":4,"cantidad":10}]}
				""")
				.andExpect(status().isCreated());
	}

	private int stock(long productoId) {
		return jdbcTemplate.queryForObject("SELECT stock_actual FROM productos WHERE id = ?", Integer.class, productoId);
	}

	private int contarMovimientos() {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM movimientos_inventario", Integer.class);
	}

	private String bearer(String username) throws Exception {
		String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return "Bearer " + JsonPath.read(body, "$.token");
	}

}
