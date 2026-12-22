package com.sam.erp.clientes;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.sam.erp.TestcontainersConfiguration;
import com.sam.erp.usuarios.Rol;
import com.sam.erp.usuarios.Usuario;
import com.sam.erp.usuarios.UsuarioRepository;

/** Task 4.2: customer endpoints, against PostgreSQL 16 in Testcontainers. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ClienteControllerTests {

	private static final String PASSWORD = "clave-de-prueba-123";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	/** María, an operator: every customer action is open to USER. */
	private String tokenUser;

	@BeforeEach
	void prepararDatos() throws Exception {
		jdbcTemplate.execute(
				"TRUNCATE movimientos_inventario, productos, clientes, usuarios RESTART IDENTITY CASCADE");
		jdbcTemplate.update("""
				INSERT INTO clientes (nombre, telefono, tipo_cliente, frecuencia_recompra_dias, activo) VALUES
				  ('Pulpería La Esperanza', '+504 9876-5432', 'MAYORISTA', 15, true),   -- CLI-0001
				  ('Juan Pérez',            '+504 3311-2200', 'DETALLE',   30, true),   -- CLI-0002
				  ('Hotel Los Pinos',       NULL,             'MAYORISTA', 45, true),   -- CLI-0003
				  ('Juana Antigua',         '+504 0000-0000', 'DETALLE',   30, false)   -- CLI-0004, inactive
				""");
		usuarioRepository.save(new Usuario("María", "maria", passwordEncoder.encode(PASSWORD), Rol.USER));
		tokenUser = bearer("maria");
	}

	// --- GET -----------------------------------------------------------------------

	@Test
	void listsActiveCustomersSortedByName() throws Exception {
		buscar("")
				.andExpect(jsonPath("$", hasSize(3)))
				.andExpect(jsonPath("$[*].codigoCliente", contains("CLI-0003", "CLI-0002", "CLI-0001")))
				.andExpect(jsonPath("$[1].frecuenciaRecompraDias").value(30))
				.andExpect(jsonPath("$[1].tipoCliente").value("DETALLE"));
	}

	@Test
	void searchesByNamePhoneOrCodeIgnoringCase() throws Exception {
		buscar("?q=JUAN").andExpect(jsonPath("$[*].codigoCliente", contains("CLI-0002")));
		buscar("?q=cli-0001").andExpect(jsonPath("$[*].nombre", contains("Pulpería La Esperanza")));
		buscar("?q=3311").andExpect(jsonPath("$[*].codigoCliente", contains("CLI-0002")));
		buscar("?q=%25").andExpect(jsonPath("$", hasSize(0)));   // a literal "%" matches nothing
	}

	@Test
	void searchByNameIgnoresAccentsBothWays() throws Exception {
		for (String escrito : new String[] { "pulperia", "PULPERÍA", "juan perez", "Juán Pérez" }) {
			mvc.perform(get("/api/clientes").param("q", escrito).header(HttpHeaders.AUTHORIZATION, tokenUser))
					.andExpect(jsonPath("$", hasSize(1)));
		}
	}

	@Test
	void findsAPhoneHoweverItIsTyped() throws Exception {
		// Stored as "+504 9876-5432" (CLI-0001).
		for (String escrito : new String[] { "98765432", "9876 5432", "9876-5432", "+504 98765432",
				"50498765432", "(504) 9876.5432", "8765" }) {
			mvc.perform(get("/api/clientes").param("q", escrito).header(HttpHeaders.AUTHORIZATION, tokenUser))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$[*].codigoCliente", contains("CLI-0001")));
		}
		// Not a phone number: no digit-only matching ("cli-0001" must not find phones ending in 0001...).
		buscar("?q=cli-0002").andExpect(jsonPath("$[*].codigoCliente", contains("CLI-0002")));
		// Fewer than 3 digits: only the normal text search ("98" is in "9876-5432").
		buscar("?q=98").andExpect(jsonPath("$[*].codigoCliente", contains("CLI-0001")));
		buscar("?q=0000000").andExpect(jsonPath("$", hasSize(0)));   // only the inactive customer has it
	}

	@Test
	void inactiveCustomersOnlyWhenAsked() throws Exception {
		buscar("?q=juan").andExpect(jsonPath("$", hasSize(1)));
		buscar("?q=juan&incluirInactivos=true")
				.andExpect(jsonPath("$[*].codigoCliente", contains("CLI-0002", "CLI-0004")));   // "Juan Pérez" < "Juana Antigua"
	}

	@Test
	void getsOneCustomerOr404() throws Exception {
		mvc.perform(get("/api/clientes/3").header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.codigoCliente").value("CLI-0003"))
				.andExpect(jsonPath("$.frecuenciaRecompraDias").value(45));
		mvc.perform(get("/api/clientes/999").header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value(containsString("999")));
	}

	@Test
	void withoutTokenGets401() throws Exception {
		mvc.perform(get("/api/clientes")).andExpect(status().isUnauthorized());
	}

	// --- POST ----------------------------------------------------------------------

	@Test
	void userRegistersCustomerWithGeneratedCodeAndDefaultCycleOf30() throws Exception {
		crear("""
				{"nombre":"  Abarrotería Mendoza ","telefono":"+504 2233-4455","tipoCliente":"MAYORISTA",
				 "direccion":"  ","codigoCliente":"CLI-9999","activo":false}
				""")
				.andExpect(status().isCreated())
				.andExpect(header().string(HttpHeaders.LOCATION, "/api/clientes/5"))
				.andExpect(jsonPath("$.codigoCliente").value("CLI-0005"))     // the code sent is ignored
				.andExpect(jsonPath("$.nombre").value("Abarrotería Mendoza"))
				.andExpect(jsonPath("$.frecuenciaRecompraDias").value(30))
				.andExpect(jsonPath("$.direccion").doesNotExist())            // blank becomes null
				.andExpect(jsonPath("$.activo").value(true))                  // new customers start active
				.andExpect(jsonPath("$.creadoEn").exists());
	}

	@Test
	void registersCustomerWithItsOwnCycle() throws Exception {
		crear("{\"nombre\":\"Lavandería El Sol\",\"tipoCliente\":\"MAYORISTA\",\"frecuenciaRecompraDias\":7}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.frecuenciaRecompraDias").value(7));
	}

	@Test
	void invalidCustomerGets400() throws Exception {
		crear("{\"nombre\":\"\",\"tipoCliente\":\"DETALLE\"}").andExpect(status().isBadRequest());
		crear("{\"nombre\":\"X\"}").andExpect(status().isBadRequest());
		crear("{\"nombre\":\"X\",\"tipoCliente\":\"VIP\"}").andExpect(status().isBadRequest());
		crear("{\"nombre\":\"X\",\"tipoCliente\":\"DETALLE\",\"frecuenciaRecompraDias\":0}")
				.andExpect(status().isBadRequest());
		crear("{\"nombre\":\"X\",\"tipoCliente\":\"DETALLE\",\"frecuenciaRecompraDias\":366}")
				.andExpect(status().isBadRequest());
		crear("{\"nombre\":\"X\",\"tipoCliente\":\"DETALLE\",\"telefono\":\"llamar a Juan\"}")
				.andExpect(status().isBadRequest());
	}

	// --- PUT -----------------------------------------------------------------------

	@Test
	void userUpdatesContactCycleAndNotesButNeverTheCode() throws Exception {
		actualizar(2, """
				{"nombre":"Juan Pérez López","telefono":"+504 3311-9999","tipoCliente":"MAYORISTA",
				 "frecuenciaRecompraDias":20,"direccion":"Barrio Abajo","notas":"Prefiere WhatsApp",
				 "activo":true,"codigoCliente":"CLI-0777"}
				""")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.codigoCliente").value("CLI-0002"))
				.andExpect(jsonPath("$.nombre").value("Juan Pérez López"))
				.andExpect(jsonPath("$.tipoCliente").value("MAYORISTA"))
				.andExpect(jsonPath("$.frecuenciaRecompraDias").value(20))
				.andExpect(jsonPath("$.notas").value("Prefiere WhatsApp"));

		mvc.perform(get("/api/clientes/2").header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(jsonPath("$.telefono").value("+504 3311-9999"));
	}

	@Test
	void deactivatedCustomerLeavesTheDefaultList() throws Exception {
		actualizar(1, """
				{"nombre":"Pulpería La Esperanza","tipoCliente":"MAYORISTA","frecuenciaRecompraDias":15,"activo":false}
				""")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.activo").value(false))
				.andExpect(jsonPath("$.telefono").doesNotExist());   // PUT replaces everything

		buscar("").andExpect(jsonPath("$[*].codigoCliente", contains("CLI-0003", "CLI-0002")));
	}

	@Test
	void updateNeedsEveryRequiredFieldAndAnExistingCustomer() throws Exception {
		// PUT is a full replacement: the cycle and the active flag must be sent
		actualizar(1, "{\"nombre\":\"X\",\"tipoCliente\":\"DETALLE\",\"activo\":true}")
				.andExpect(status().isBadRequest());
		actualizar(1, "{\"nombre\":\"X\",\"tipoCliente\":\"DETALLE\",\"frecuenciaRecompraDias\":30}")
				.andExpect(status().isBadRequest());
		actualizar(999, "{\"nombre\":\"X\",\"tipoCliente\":\"DETALLE\",\"frecuenciaRecompraDias\":30,\"activo\":true}")
				.andExpect(status().isNotFound());
	}

	// --- DELETE (SUPER_USER only, never with movements) ------------------------------

	@Test
	void superUserDeletesACustomerWithNoMovements() throws Exception {
		String tokenSuper = nuevaCuenta("tecnico", Rol.SUPER_USER);
		borrar(3, tokenSuper).andExpect(status().isNoContent());
		mvc.perform(get("/api/clientes/3").header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isNotFound());
		borrar(3, tokenSuper).andExpect(status().isNotFound());
	}

	@Test
	void onlySuperUserCanDelete() throws Exception {
		borrar(3, tokenUser).andExpect(status().isForbidden());
		borrar(3, nuevaCuenta("carlos", Rol.ADMIN)).andExpect(status().isForbidden());
		mvc.perform(get("/api/clientes/3").header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isOk());
	}

	@Test
	void customerWithMovementsIsNeverDeleted() throws Exception {
		Long usuarioId = jdbcTemplate.queryForObject("SELECT id FROM usuarios WHERE username = 'maria'", Long.class);
		jdbcTemplate.update("INSERT INTO productos (nombre, stock_actual) VALUES ('Cloro', 10)");
		jdbcTemplate.update("""
				INSERT INTO movimientos_inventario (producto_id, cliente_id, usuario_id, tipo_movimiento, cantidad)
				VALUES (1, 2, ?, 'SALIDA', 1)
				""", usuarioId);

		borrar(2, nuevaCuenta("tecnico", Rol.SUPER_USER))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail", containsString("Desactívelo")));
		mvc.perform(get("/api/clientes/2").header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isOk());
	}

	// --- helpers -------------------------------------------------------------------

	private ResultActions borrar(long id, String token) throws Exception {
		return mvc.perform(delete("/api/clientes/" + id).header(HttpHeaders.AUTHORIZATION, token));
	}

	private String nuevaCuenta(String username, Rol rol) throws Exception {
		usuarioRepository.save(new Usuario(username, username, passwordEncoder.encode(PASSWORD), rol));
		return bearer(username);
	}

	private ResultActions buscar(String query) throws Exception {
		return mvc.perform(get("/api/clientes" + query).header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isOk());
	}

	private ResultActions crear(String json) throws Exception {
		return mvc.perform(post("/api/clientes").header(HttpHeaders.AUTHORIZATION, tokenUser)
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions actualizar(long id, String json) throws Exception {
		return mvc.perform(put("/api/clientes/" + id).header(HttpHeaders.AUTHORIZATION, tokenUser)
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private String bearer(String username) throws Exception {
		String body = mvc.perform(login(username))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return "Bearer " + JsonPath.read(body, "$.token");
	}

	private static MockHttpServletRequestBuilder login(String username) {
		return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD));
	}

}
