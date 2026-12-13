package com.sam.erp.usuarios;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sam.erp.TestcontainersConfiguration;

/**
 * Checks the role rules with real tokens against stand-in endpoints (the real
 * inventory and user-management endpoints arrive in later tasks).
 */
@Import({ TestcontainersConfiguration.class, RolePermissionsTests.EndpointsDePrueba.class })
@SpringBootTest
@AutoConfigureMockMvc
class RolePermissionsTests {

	private static final ResultMatcher PERMITIDO = status().isOk();
	private static final ResultMatcher PROHIBIDO = status().isForbidden();

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private TokenService tokenService;

	private final Map<Rol, String> tokens = new java.util.EnumMap<>(Rol.class);

	@BeforeEach
	void crearUnaCuentaPorRol() {
		usuarioRepository.deleteAll();
		for (Rol rol : Rol.values()) {
			Usuario usuario = usuarioRepository.save(
					new Usuario("Prueba " + rol, "prueba_" + rol.name().toLowerCase(), "{noop}x", rol));
			tokens.put(rol, tokenService.emitir(usuario).token());
		}
	}

	@Test
	void userReachesSharedAreasOnly() throws Exception {
		comprobar(Rol.USER, "/api/inventario/prueba", PERMITIDO);
		comprobar(Rol.USER, "/api/auth/me", PERMITIDO);
		comprobar(Rol.USER, "/api/usuarios/prueba", PROHIBIDO);
		comprobar(Rol.USER, "/api/sistema/prueba", PROHIBIDO);
		comprobarPost(Rol.USER, "/api/inventario/ajuste-prueba", PROHIBIDO);
	}

	@Test
	void adminAlsoManagesUsersAndAdjustmentsButNotSystem() throws Exception {
		comprobar(Rol.ADMIN, "/api/inventario/prueba", PERMITIDO);
		comprobar(Rol.ADMIN, "/api/usuarios/prueba", PERMITIDO);
		comprobar(Rol.ADMIN, "/api/sistema/prueba", PROHIBIDO);
		comprobarPost(Rol.ADMIN, "/api/inventario/ajuste-prueba", PERMITIDO);
	}

	@Test
	void superUserReachesEverything() throws Exception {
		comprobar(Rol.SUPER_USER, "/api/inventario/prueba", PERMITIDO);
		comprobar(Rol.SUPER_USER, "/api/usuarios/prueba", PERMITIDO);
		comprobar(Rol.SUPER_USER, "/api/sistema/prueba", PERMITIDO);
		comprobarPost(Rol.SUPER_USER, "/api/inventario/ajuste-prueba", PERMITIDO);
	}

	@Test
	void forbiddenAnswersWithProblemJson() throws Exception {
		mvc.perform(get("/api/sistema/prueba").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.get(Rol.USER)))
				.andExpect(status().isForbidden())
				.andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/problem+json;charset=UTF-8"))
				.andExpect(jsonPath("$.status").value(403))
				.andExpect(jsonPath("$.title").value("Acceso denegado"));
	}

	@Test
	void missingOrBadTokenAnswers401WithProblemJson() throws Exception {
		mvc.perform(get("/api/inventario/prueba"))
				.andExpect(status().isUnauthorized())
				.andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE))
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.title").value("No autenticado"));

		mvc.perform(get("/api/inventario/prueba").header(HttpHeaders.AUTHORIZATION, "Bearer no-es-un-token"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.title").value("No autenticado"));
	}

	private void comprobar(Rol rol, String url, ResultMatcher esperado) throws Exception {
		mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.get(rol)))
				.andExpect(esperado);
	}

	private void comprobarPost(Rol rol, String url, ResultMatcher esperado) throws Exception {
		mvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.get(rol)))
				.andExpect(esperado);
	}

	/** Stand-in endpoints, one per protected area, only present in this test. */
	@TestConfiguration(proxyBeanMethods = false)
	static class EndpointsDePrueba {

		@RestController
		static class Endpoints {

			@GetMapping("/api/inventario/prueba")
			String inventario() {
				return "ok";
			}

			@PostMapping("/api/inventario/ajuste-prueba")
			@PreAuthorize("hasRole('ADMIN')")
			String ajusteAutorizado() {
				return "ok";
			}

			@GetMapping("/api/usuarios/prueba")
			String usuarios() {
				return "ok";
			}

			@GetMapping("/api/sistema/prueba")
			String sistema() {
				return "ok";
			}

		}

	}

}
