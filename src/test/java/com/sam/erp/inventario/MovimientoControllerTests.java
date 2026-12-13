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
 * Stock entries and exits through the API (task 3.3). The clock is pinned to
 * 15 Dec 2026 at 23:30 in Honduras, which is already 16 Dec in UTC and in Spain:
 * repurchase dates must still count from the 15th.
 */
@Import({ TestcontainersConfiguration.class, MovimientoControllerTests.RelojFijo.class })
@SpringBootTest
@AutoConfigureMockMvc
class MovimientoControllerTests {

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
				  ('Producto retirado', 'Caja', 5, false)   -- id 2, inactive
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
	void entradaAddsStockAndIsSignedByTheLoggedInUser() throws Exception {
		movimiento("""
				{"productoId":1,"tipoMovimiento":"ENTRADA","cantidad":10,"motivo":"Compra a proveedor","usuarioId":1}
				""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.tipoMovimiento").value("ENTRADA"))
				.andExpect(jsonPath("$.cantidad").value(10))
				.andExpect(jsonPath("$.stockResultante").value(10))
				.andExpect(jsonPath("$.registradoPor").value("maria"))   // "usuarioId":1 (carlos) is ignored
				.andExpect(jsonPath("$.fechaProximaRecompra").doesNotExist());

		assertThat(stock(1)).isEqualTo(10);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT u.username FROM movimientos_inventario m JOIN usuarios u ON u.id = m.usuario_id",
				String.class)).isEqualTo("maria");
	}

	@Test
	void salidaTakesStockOut() throws Exception {
		entrada(1, 10);

		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":4}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.stockResultante").value(6));
		assertThat(stock(1)).isEqualTo(6);
	}

	@Test
	void salidaLargerThanStockIsRejectedAndNothingIsSaved() throws Exception {
		entrada(1, 3);

		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":4,\"clienteId\":1}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Stock insuficiente para PROD-0001: hay 3 y se pidieron 4."));

		assertThat(stock(1)).isEqualTo(3);
		assertThat(contarMovimientos()).isEqualTo(1);   // only the ENTRADA
	}

	@Test
	void salidaToACustomerSetsTheRepurchaseDateFromHondurasToday() throws Exception {
		entrada(1, 10);

		// 15 Dec (Honduras) + 30 days = 14 Jan, even though it is already 16 Dec in UTC
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":2,\"clienteId\":1}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.clienteId").value(1))
				.andExpect(jsonPath("$.fechaProximaRecompra").value("2027-01-14"));

		// another customer, 15-day cycle
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":1,\"clienteId\":2}")
				.andExpect(jsonPath("$.fechaProximaRecompra").value("2026-12-30"));
	}

	@Test
	void newSaleClosesTheCustomersPreviousReminderForThatProduct() throws Exception {
		entrada(1, 10);
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":2,\"clienteId\":1}");
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":2,\"clienteId\":2}");

		// Juan buys again: his old reminder closes, the Pulpería's stays open
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":1,\"clienteId\":1}")
				.andExpect(status().isCreated());

		assertThat(jdbcTemplate.queryForList("""
				SELECT cliente_id FROM movimientos_inventario
				WHERE alerta_recompra_atendida = FALSE AND fecha_proxima_recompra IS NOT NULL
				ORDER BY cliente_id
				""", Long.class)).containsExactly(1L, 2L);
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM movimientos_inventario
				WHERE cliente_id = 1 AND alerta_recompra_atendida = TRUE
				""", Integer.class)).isEqualTo(1);
		assertThat(stock(1)).isEqualTo(5);
	}

	@Test
	void unknownOrInactiveProductAndCustomerAreRejected() throws Exception {
		entrada(1, 10);

		movimiento("{\"productoId\":99,\"tipoMovimiento\":\"ENTRADA\",\"cantidad\":1}")
				.andExpect(status().isNotFound());
		movimiento("{\"productoId\":2,\"tipoMovimiento\":\"ENTRADA\",\"cantidad\":1}")
				.andExpect(status().isBadRequest());
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":1,\"clienteId\":99}")
				.andExpect(status().isNotFound());
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":1,\"clienteId\":3}")
				.andExpect(status().isBadRequest());

		assertThat(stock(1)).isEqualTo(10);
	}

	@Test
	void invalidRequestsGet400() throws Exception {
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"ENTRADA\",\"cantidad\":0}")
				.andExpect(status().isBadRequest());
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"ENTRADA\",\"cantidad\":-5}")
				.andExpect(status().isBadRequest());
		movimiento("{\"productoId\":1,\"cantidad\":5}")
				.andExpect(status().isBadRequest());
		movimiento("{\"productoId\":1,\"tipoMovimiento\":\"REGALO\",\"cantidad\":5}")
				.andExpect(status().isBadRequest());
	}

	@Test
	void requiresLogin() throws Exception {
		mvc.perform(post("/api/inventario/movimientos").contentType(MediaType.APPLICATION_JSON)
				.content("{\"productoId\":1,\"tipoMovimiento\":\"ENTRADA\",\"cantidad\":1}"))
				.andExpect(status().isUnauthorized());
	}

	// --- helpers -------------------------------------------------------------------

	private ResultActions movimiento(String json) throws Exception {
		return mvc.perform(post("/api/inventario/movimientos")
				.header(HttpHeaders.AUTHORIZATION, tokenMaria)
				.contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private void entrada(long productoId, int cantidad) throws Exception {
		movimiento("{\"productoId\":%d,\"tipoMovimiento\":\"ENTRADA\",\"cantidad\":%d}".formatted(productoId, cantidad))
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
