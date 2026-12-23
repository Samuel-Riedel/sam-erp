package com.sam.erp.inventario;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

/** Sales of a period (GET /api/inventario/ventas/resumen). "Today" is 15 Dec 2026 in Honduras. */
@Import({ TestcontainersConfiguration.class, ResumenVentasTests.RelojFijo.class })
@SpringBootTest
@AutoConfigureMockMvc
class ResumenVentasTests {

	private static final String PASSWORD = "clave-de-prueba-123";

	@TestConfiguration(proxyBeanMethods = false)
	static class RelojFijo {

		@Bean
		@Primary
		Clock relojFijo() {
			return Clock.fixed(Instant.parse("2026-12-16T05:30:00Z"), ZoneId.of("America/Tegucigalpa"));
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

	private String token;

	@BeforeEach
	void prepararDatos() throws Exception {
		jdbcTemplate.execute(
				"TRUNCATE movimientos_inventario, productos, clientes, usuarios RESTART IDENTITY CASCADE");
		jdbcTemplate.update("""
				INSERT INTO productos (nombre, presentacion, stock_actual, stock_minimo, activo) VALUES
				  ('Jabón', 'Caja', 50, 5, true), ('Cloro', 'Galón', 50, 5, true)
				""");
		jdbcTemplate.update("""
				INSERT INTO clientes (nombre, tipo_cliente, frecuencia_recompra_dias, activo) VALUES
				  ('Doña Marta', 'DETALLE', 30, true), ('Doña Sofía', 'DETALLE', 30, true)
				""");
		usuarioRepository.save(new Usuario("María", "maria", passwordEncoder.encode(PASSWORD), Rol.USER));
		String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"maria\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		token = "Bearer " + JsonPath.read(body, "$.token");
	}

	@Test
	void aSaleOfSeveralProductsCountsOnceAndEntriesDoNotCount() throws Exception {
		vender(1);   // two products in one go: one sale
		vender(1);
		vender(2);
		vender(null);
		mvc.perform(post("/api/inventario/movimientos").header(HttpHeaders.AUTHORIZATION, token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"productoId\":1,\"tipoMovimiento\":\"ENTRADA\",\"cantidad\":5}"))
				.andExpect(status().isCreated());
		// the database stamps the real date, so ask for a period that surely holds it
		resumen("?desde=2000-01-01&hasta=2100-01-01")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalVentas").value(4))
				.andExpect(jsonPath("$.ventasSinCliente").value(1))
				.andExpect(jsonPath("$.clientes.length()").value(2))
				.andExpect(jsonPath("$.clientes[0].cliente").value("Doña Marta"))
				.andExpect(jsonPath("$.clientes[0].ventas").value(2))
				.andExpect(jsonPath("$.clientes[1].ventas").value(1));
	}

	@Test
	void manualAdjustmentsAreNotSales() throws Exception {
		salida("Ajuste manual");
		salida("Ajuste manual: envase roto");
		salida("Venta en la tienda");
		vender(1);

		resumen("?desde=2000-01-01&hasta=2100-01-01")
				.andExpect(jsonPath("$.totalVentas").value(2))
				.andExpect(jsonPath("$.ventasSinCliente").value(1))
				.andExpect(jsonPath("$.clientes.length()").value(1));
	}

	private void salida(String motivo) throws Exception {
		mvc.perform(post("/api/inventario/movimientos").header(HttpHeaders.AUTHORIZATION, token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"productoId\":1,\"tipoMovimiento\":\"SALIDA\",\"cantidad\":1,\"motivo\":\"" + motivo + "\"}"))
				.andExpect(status().isCreated());
	}

	@Test
	void bothDaysAreIncludedInHondurasTime() throws Exception {
		venta("2026-11-30T23:59:00-06:00");
		venta("2026-12-01T00:00:00-06:00");
		venta("2026-12-30T23:59:00-06:00");
		venta("2026-12-31T00:00:00-06:00");

		resumen("?desde=2026-12-01&hasta=2026-12-30")
				.andExpect(jsonPath("$.totalVentas").value(2))
				.andExpect(jsonPath("$.clientes[0].ventas").value(2));
	}

	@Test
	void withoutDatesItIsTheCurrentMonthAndAnEmptyOneIsZero() throws Exception {
		resumen("")
				.andExpect(jsonPath("$.desde").value("2026-12-01"))
				.andExpect(jsonPath("$.hasta").value("2026-12-15"))
				.andExpect(jsonPath("$.totalVentas").value(0))
				.andExpect(jsonPath("$.clientes.length()").value(0));
	}

	@Test
	void wrongDatesAre400AndNoTokenIs401() throws Exception {
		resumen("?desde=2026-12-10&hasta=2026-12-01").andExpect(status().isBadRequest());
		resumen("?desde=ayer").andExpect(status().isBadRequest());
		mvc.perform(get("/api/inventario/ventas/resumen")).andExpect(status().isUnauthorized());
	}

	private ResultActions resumen(String consulta) throws Exception {
		return mvc.perform(get("/api/inventario/ventas/resumen" + consulta).header(HttpHeaders.AUTHORIZATION, token));
	}

	private void vender(Integer clienteId) throws Exception {
		mvc.perform(post("/api/inventario/pedidos").header(HttpHeaders.AUTHORIZATION, token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"tipoMovimiento\":\"SALIDA\",\"clienteId\":" + clienteId
								+ ",\"lineas\":[{\"productoId\":1,\"cantidad\":1},{\"productoId\":2,\"cantidad\":1}]}"))
				.andExpect(status().isCreated());
	}

	/** A sale to customer 1 at a chosen moment (the API always uses "now"). */
	private void venta(String momento) {
		jdbcTemplate.update("""
				INSERT INTO movimientos_inventario
				  (producto_id, cliente_id, usuario_id, tipo_movimiento, cantidad, fecha_movimiento)
				VALUES (1, 1, (SELECT id FROM usuarios LIMIT 1), 'SALIDA', 1, ?::timestamptz)
				""", momento);
	}

}
