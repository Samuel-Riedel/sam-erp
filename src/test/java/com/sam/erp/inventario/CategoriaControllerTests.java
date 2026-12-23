package com.sam.erp.inventario;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.sam.erp.TestcontainersConfiguration;
import com.sam.erp.usuarios.Rol;
import com.sam.erp.usuarios.Usuario;
import com.sam.erp.usuarios.UsuarioRepository;

/** Categories and the product codes they give. */
@Import({ TestcontainersConfiguration.class, CategoriaControllerTests.RelojFijo.class })
@SpringBootTest
@AutoConfigureMockMvc
class CategoriaControllerTests {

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
				"TRUNCATE movimientos_inventario, productos, categorias, clientes, usuarios RESTART IDENTITY CASCADE");
		usuarioRepository.save(new Usuario("Carlos", "carlos", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
		String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"carlos\",\"password\":\"" + PASSWORD + "\"}"))
				.andReturn().getResponse().getContentAsString();
		token = "Bearer " + JsonPath.read(body, "$.token");
	}

	@Test
	void eachCategoryNumbersItsOwnProductsAndACodeNeverChanges() throws Exception {
		enviar(post("/api/categorias"), "{\"nombre\":\"Casa\",\"prefijo\":\"cas\"}")
				.andExpect(status().isCreated()).andExpect(jsonPath("$.prefijo").value("CAS"));
		enviar(post("/api/categorias"), "{\"nombre\":\"Vehículo\",\"prefijo\":\"VEH\"}")
				.andExpect(status().isCreated());

		producto("Cloro", 1).andExpect(jsonPath("$.codigoSku").value("CAS-0001"));
		producto("Cera", 2).andExpect(jsonPath("$.codigoSku").value("VEH-0001"));
		producto("Jabón", 1).andExpect(jsonPath("$.codigoSku").value("CAS-0002"));
		producto("Antiguo", null).andExpect(jsonPath("$.codigoSku").value("PROD-0004"));

		// first category: new code; a later change of category keeps it
		editar(4, 2).andExpect(jsonPath("$.codigoSku").value("VEH-0002"));
		editar(4, 1).andExpect(jsonPath("$.codigoSku").value("VEH-0002"))
				.andExpect(jsonPath("$.categoria").value("Casa"));
		editar(4, null).andExpect(jsonPath("$.categoria").value("Casa"));
	}

	@Test
	void repeatedNameOrLettersAre409AndBadLetters400() throws Exception {
		enviar(post("/api/categorias"), "{\"nombre\":\"Casa\",\"prefijo\":\"CAS\"}").andExpect(status().isCreated());
		enviar(post("/api/categorias"), "{\"nombre\":\"casa\",\"prefijo\":\"HOG\"}").andExpect(status().isConflict());
		enviar(post("/api/categorias"), "{\"nombre\":\"Castillo\",\"prefijo\":\"cas\"}").andExpect(status().isConflict());
		enviar(post("/api/categorias"), "{\"nombre\":\"Otra\",\"prefijo\":\"A1\"}").andExpect(status().isBadRequest());
	}

	@Test
	void aProductPhotoIsSavedShownAndRemoved() throws Exception {
		producto("Cloro", null).andExpect(jsonPath("$.imagenVersion").value(0));
		String foto = "data:image/jpeg;base64,/9j/4AAQ";
		enviar(put("/api/productos/1/imagen"), "{\"datos\":\"" + foto + "\"}").andExpect(status().isNoContent());
		enviar(get("/api/productos/1/imagen"), "").andExpect(jsonPath("$.datos").value(foto));
		enviar(get("/api/productos/1"), "").andExpect(jsonPath("$.imagenVersion").value(1));
		enviar(put("/api/productos/1/imagen"), "{\"datos\":\"data:image/png;base64,AAAA\"}")
				.andExpect(status().isBadRequest());
		enviar(put("/api/productos/99/imagen"), "{\"datos\":\"" + foto + "\"}").andExpect(status().isNotFound());
		enviar(delete("/api/productos/1/imagen"), "").andExpect(status().isNoContent());
		enviar(get("/api/productos/1/imagen"), "").andExpect(status().isNotFound());
	}

	private ResultActions producto(String nombre, Integer categoria) throws Exception {
		return enviar(post("/api/productos"),
				"{\"nombre\":\"" + nombre + "\",\"stockMinimo\":0,\"categoriaId\":" + categoria + "}")
				.andExpect(status().isCreated());
	}

	private ResultActions editar(int id, Integer categoria) throws Exception {
		return enviar(put("/api/productos/" + id),
				"{\"nombre\":\"Antiguo\",\"stockMinimo\":0,\"activo\":true,\"categoriaId\":" + categoria + "}")
				.andExpect(status().isOk());
	}

	private ResultActions enviar(MockHttpServletRequestBuilder peticion, String cuerpo) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, token)
				.contentType(MediaType.APPLICATION_JSON).content(cuerpo));
	}

}
