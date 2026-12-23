package com.sam.erp.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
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

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ProductoControllerTests {

	private static final String PASSWORD = "clave-de-prueba-123";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private String tokenAdmin;
	private String tokenUser;

	/**
	 * Fresh data for every test. Sample stock is inserted with SQL only to set up
	 * the scenario; the API itself never lets stock be written directly.
	 */
	@BeforeEach
	void prepararDatos() throws Exception {
		jdbcTemplate.execute(
				"TRUNCATE movimientos_inventario, productos, clientes, usuarios RESTART IDENTITY CASCADE");
		jdbcTemplate.update("""
				INSERT INTO productos (nombre, presentacion, stock_actual, stock_minimo, activo) VALUES
				  ('Jabón líquido lavaplatos', 'Botella 750 ml',  6, 12, true),   -- PROD-0001, low
				  ('Cloro líquido',            'Galón 3.78 L',   34, 10, true),   -- PROD-0002
				  ('Detergente en polvo',      'Bolsa 1 kg',     30, 15, true),   -- PROD-0003
				  ('Ambientador viejo',        'Spray 400 ml',    0,  5, false)   -- PROD-0004, inactive
				""");
		usuarioRepository.save(new Usuario("Carlos", "carlos", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
		usuarioRepository.save(new Usuario("María", "maria", passwordEncoder.encode(PASSWORD), Rol.USER));
		tokenAdmin = bearer("carlos");
		tokenUser = bearer("maria");
	}

	// --- GET -----------------------------------------------------------------------

	@Test
	void everyRoleListsActiveProductsSortedByName() throws Exception {
		mvc.perform(get("/api/productos").header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(3)))
				.andExpect(jsonPath("$[*].nombre",
						contains("Cloro líquido", "Detergente en polvo", "Jabón líquido lavaplatos")))
				.andExpect(jsonPath("$[2].codigoSku").value("PROD-0001"))
				.andExpect(jsonPath("$[2].stockBajo").value(true))
				.andExpect(jsonPath("$[0].stockBajo").value(false));
	}

	@Test
	void searchesByNameOrSkuIgnoringCase() throws Exception {
		buscar("?q=JABÓN").andExpect(jsonPath("$[*].codigoSku", contains("PROD-0001")));
		buscar("?q=prod-0002").andExpect(jsonPath("$[*].nombre", contains("Cloro líquido")));
		buscar("?q=líquido").andExpect(jsonPath("$", hasSize(2)));
		buscar("?q=%25").andExpect(jsonPath("$", hasSize(0)));   // a literal "%" matches nothing
	}

	@Test
	void filtersLowStockAndCanIncludeInactiveProducts() throws Exception {
		buscar("?stockBajo=true").andExpect(jsonPath("$[*].codigoSku", contains("PROD-0001")));
		buscar("?incluirInactivos=true").andExpect(jsonPath("$", hasSize(4)));
		buscar("?stockBajo=true&incluirInactivos=true")
				.andExpect(jsonPath("$[*].codigoSku", contains("PROD-0004", "PROD-0001")));
	}

	@Test
	void getsOneProductOr404() throws Exception {
		mvc.perform(get("/api/productos/2").header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.codigoSku").value("PROD-0002"))
				.andExpect(jsonPath("$.stockActual").value(34));
		mvc.perform(get("/api/productos/999").header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isNotFound());
	}

	// --- POST ----------------------------------------------------------------------

	@Test
	void adminCreatesProductWithZeroStockAndGeneratedSku() throws Exception {
		mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, tokenAdmin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nombre":"  Suavizante de ropa ","presentacion":"Galón 3.78 L","stockMinimo":6,"stockActual":500}
						"""))
				.andExpect(status().isCreated())
				.andExpect(header().string(HttpHeaders.LOCATION, "/api/productos/5"))
				.andExpect(jsonPath("$.codigoSku").value("PROD-0005"))
				.andExpect(jsonPath("$.nombre").value("Suavizante de ropa"))
				.andExpect(jsonPath("$.stockActual").value(0))          // "stockActual":500 is ignored
				.andExpect(jsonPath("$.stockBajo").value(true))
				.andExpect(jsonPath("$.activo").value(true));
	}

	@Test
	void initialStockIsRecordedAsAnEntrySignedByTheUser() throws Exception {
		postNuevo("{\"nombre\":\"Cera líquida\",\"stockMinimo\":2,\"stockInicial\":12}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.stockActual").value(12))
				.andExpect(jsonPath("$.stockBajo").value(false));

		assertThat(jdbcTemplate.queryForList("""
				SELECT m.tipo_movimiento || '|' || m.cantidad || '|' || m.motivo || '|' || u.username
				FROM movimientos_inventario m JOIN usuarios u ON u.id = m.usuario_id
				WHERE m.producto_id = 5 AND m.cliente_id IS NULL AND m.fecha_proxima_recompra IS NULL
				""", String.class)).containsExactly("ENTRADA|12|Stock inicial|carlos");
		assertThat(jdbcTemplate.queryForObject("SELECT stock_actual FROM productos WHERE id = 5", Integer.class))
				.isEqualTo(12);
	}

	@Test
	void zeroOrMissingInitialStockWritesNoMovement() throws Exception {
		postNuevo("{\"nombre\":\"Uno\",\"stockMinimo\":0,\"stockInicial\":0}")
				.andExpect(status().isCreated()).andExpect(jsonPath("$.stockActual").value(0));
		postNuevo("{\"nombre\":\"Dos\",\"stockMinimo\":0,\"stockInicial\":null}")
				.andExpect(status().isCreated()).andExpect(jsonPath("$.stockActual").value(0));

		assertThat(contar("movimientos_inventario")).isZero();
	}

	@Test
	void rejectsAnImpossibleInitialStock() throws Exception {
		postNuevo("{\"nombre\":\"Mal\",\"stockMinimo\":0,\"stockInicial\":-1}").andExpect(status().isBadRequest());
		postNuevo("{\"nombre\":\"Mal\",\"stockMinimo\":0,\"stockInicial\":1000001}").andExpect(status().isBadRequest());

		assertThat(contar("productos")).isEqualTo(4);
		assertThat(contar("movimientos_inventario")).isZero();
	}

	private ResultActions postNuevo(String json) throws Exception {
		return mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, tokenAdmin)
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private int contar(String tabla) {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM " + tabla, Integer.class);
	}

	@Test
	void userCannotCreateOrEditProducts() throws Exception {
		mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, tokenUser)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"X\",\"stockMinimo\":1}"))
				.andExpect(status().isForbidden());
		mvc.perform(put("/api/productos/1").header(HttpHeaders.AUTHORIZATION, tokenUser)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"X\",\"stockMinimo\":1,\"activo\":true}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void invalidProductGets400() throws Exception {
		crear("{\"nombre\":\"\",\"stockMinimo\":1}").andExpect(status().isBadRequest());
		crear("{\"nombre\":\"X\",\"stockMinimo\":-1}").andExpect(status().isBadRequest());
		crear("{\"nombre\":\"X\"}").andExpect(status().isBadRequest());
	}

	// --- PUT -----------------------------------------------------------------------

	@Test
	void adminUpdatesDetailsButNeverTheStock() throws Exception {
		mvc.perform(put("/api/productos/2").header(HttpHeaders.AUTHORIZATION, tokenAdmin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"nombre":"Cloro concentrado","presentacion":"Galón 3.78 L","stockMinimo":40,
						 "activo":true,"stockActual":999}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nombre").value("Cloro concentrado"))
				.andExpect(jsonPath("$.stockMinimo").value(40))
				.andExpect(jsonPath("$.stockActual").value(34))
				.andExpect(jsonPath("$.stockBajo").value(true));
	}

	@Test
	void adminDeactivatesProductSoItLeavesTheDefaultList() throws Exception {
		mvc.perform(put("/api/productos/3").header(HttpHeaders.AUTHORIZATION, tokenAdmin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Detergente en polvo\",\"presentacion\":\"Bolsa 1 kg\",\"stockMinimo\":15,\"activo\":false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.activo").value(false));

		buscar("").andExpect(jsonPath("$[*].codigoSku", contains("PROD-0002", "PROD-0001")));
	}

	@Test
	void updatingUnknownProductGets404() throws Exception {
		mvc.perform(put("/api/productos/999").header(HttpHeaders.AUTHORIZATION, tokenAdmin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"X\",\"stockMinimo\":1,\"activo\":true}"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value(containsString("999")));
	}

	// --- helpers -------------------------------------------------------------------

	private org.springframework.test.web.servlet.ResultActions buscar(String query) throws Exception {
		return mvc.perform(get("/api/productos" + query).header(HttpHeaders.AUTHORIZATION, tokenUser))
				.andExpect(status().isOk());
	}

	private org.springframework.test.web.servlet.ResultActions crear(String json) throws Exception {
		return mvc.perform(post("/api/productos").header(HttpHeaders.AUTHORIZATION, tokenAdmin)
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
