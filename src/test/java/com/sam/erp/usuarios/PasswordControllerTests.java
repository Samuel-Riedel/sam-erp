package com.sam.erp.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.sam.erp.TestcontainersConfiguration;

/** Changing one's own password and resetting someone else's; both close older sessions. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class PasswordControllerTests {

	private static final String PASSWORD = "clave-de-prueba-123";
	private static final String NUEVA = "otra-clave-segura-456";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private Usuario admin;
	private Usuario otroAdmin;
	private Usuario operadora;
	private Usuario superUser;

	@BeforeEach
	void crearCuentas() {
		usuarioRepository.deleteAll();
		superUser = guardar("Samuel", "samuel", Rol.SUPER_USER);
		admin = guardar("Carlos", "carlos", Rol.ADMIN);
		otroAdmin = guardar("Ana", "ana", Rol.ADMIN);
		operadora = guardar("María", "maria", Rol.USER);
	}

	// --- PATCH /api/auth/password (own password) --------------------------------

	@Test
	void userChangesOwnPasswordGetsANewTokenAndOldSessionsClose() throws Exception {
		String sesionTelefono = bearer("maria", PASSWORD);
		String sesionComputadora = bearer("maria", PASSWORD);

		String respuesta = mvc.perform(cambiarPropia(sesionComputadora, PASSWORD, NUEVA))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usuario.username").value("maria"))
				.andExpect(content().string(not(containsString(NUEVA))))
				.andReturn().getResponse().getContentAsString();
		String sesionNueva = "Bearer " + JsonPath.read(respuesta, "$.token");

		// The fresh token works; every token issued before the change does not.
		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, sesionNueva)).andExpect(status().isOk());
		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, sesionTelefono))
				.andExpect(status().isUnauthorized());
		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, sesionComputadora))
				.andExpect(status().isUnauthorized());

		// Only the new password logs in.
		mvc.perform(login("maria", PASSWORD)).andExpect(status().isUnauthorized());
		mvc.perform(login("maria", NUEVA)).andExpect(status().isOk());
		assertThat(usuarioRepository.findByUsername("maria").orElseThrow().getVersionCredenciales()).isEqualTo(1);
	}

	@Test
	void wrongCurrentPasswordGets400AndChangesNothing() throws Exception {
		String sesion = bearer("maria", PASSWORD);

		mvc.perform(cambiarPropia(sesion, "no-es-esta-clave", NUEVA))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("La contraseña actual no es correcta."));

		// 400, not 401: the session stays open and the password is unchanged.
		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, sesion)).andExpect(status().isOk());
		mvc.perform(login("maria", PASSWORD)).andExpect(status().isOk());
	}

	@Test
	void newPasswordMustBeValidAndDifferent() throws Exception {
		String sesion = bearer("maria", PASSWORD);

		mvc.perform(cambiarPropia(sesion, PASSWORD, "corta")).andExpect(status().isBadRequest());
		mvc.perform(cambiarPropia(sesion, PASSWORD, "x".repeat(73))).andExpect(status().isBadRequest());
		mvc.perform(cambiarPropia(sesion, PASSWORD, PASSWORD))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("La contraseña nueva debe ser distinta de la actual."));
		assertThat(usuarioRepository.findByUsername("maria").orElseThrow().getVersionCredenciales()).isZero();
	}

	@Test
	void changingOwnPasswordNeedsALogin() throws Exception {
		mvc.perform(patch("/api/auth/password")
				.contentType(MediaType.APPLICATION_JSON)
				.content(json(PASSWORD, NUEVA)))
				.andExpect(status().isUnauthorized());
	}

	// --- PATCH /api/usuarios/{id}/password (reset) -------------------------------

	@Test
	void adminResetsAUserPasswordAndThatUserIsLoggedOutAtOnce() throws Exception {
		String sesionMaria = bearer("maria", PASSWORD);

		mvc.perform(restablecer("carlos", operadora.getId(), NUEVA))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("maria"))
				.andExpect(content().string(not(containsString("$2a$"))));

		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, sesionMaria))
				.andExpect(status().isUnauthorized());
		mvc.perform(login("maria", PASSWORD)).andExpect(status().isUnauthorized());
		mvc.perform(login("maria", NUEVA)).andExpect(status().isOk());
	}

	@Test
	void resetFollowsTheSameRoleRulesAsCreatingAccounts() throws Exception {
		// ADMIN: only USER accounts.
		mvc.perform(restablecer("carlos", otroAdmin.getId(), NUEVA)).andExpect(status().isForbidden());
		mvc.perform(restablecer("carlos", superUser.getId(), NUEVA)).andExpect(status().isForbidden());
		// USER: never (URL rule).
		mvc.perform(restablecer("maria", admin.getId(), NUEVA)).andExpect(status().isForbidden());
		// SUPER_USER: any account.
		mvc.perform(restablecer("samuel", admin.getId(), NUEVA)).andExpect(status().isOk());

		mvc.perform(login("ana", PASSWORD)).andExpect(status().isOk());
		mvc.perform(login("carlos", NUEVA)).andExpect(status().isOk());
	}

	@Test
	void ownAccountMustUseChangePasswordNotReset() throws Exception {
		mvc.perform(restablecer("carlos", admin.getId(), NUEVA))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.detail").value(containsString("Cambiar contraseña")));
	}

	@Test
	void resetValidatesInputAndUnknownAccount() throws Exception {
		mvc.perform(restablecer("carlos", operadora.getId(), "corta")).andExpect(status().isBadRequest());
		mvc.perform(restablecer("carlos", 999_999L, NUEVA)).andExpect(status().isNotFound());
	}

	// --- helpers -----------------------------------------------------------------

	private Usuario guardar(String nombre, String username, Rol rol) {
		return usuarioRepository.save(new Usuario(nombre, username, passwordEncoder.encode(PASSWORD), rol));
	}

	private String bearer(String username, String password) throws Exception {
		String respuesta = mvc.perform(login(username, password))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return "Bearer " + JsonPath.read(respuesta, "$.token");
	}

	private static MockHttpServletRequestBuilder login(String username, String password) {
		return post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}");
	}

	private static MockHttpServletRequestBuilder cambiarPropia(String bearer, String actual, String nueva) {
		return patch("/api/auth/password")
				.header(HttpHeaders.AUTHORIZATION, bearer)
				.contentType(MediaType.APPLICATION_JSON)
				.content(json(actual, nueva));
	}

	private MockHttpServletRequestBuilder restablecer(String actor, Long id, String nueva) throws Exception {
		return patch("/api/usuarios/" + id + "/password")
				.header(HttpHeaders.AUTHORIZATION, bearer(actor, PASSWORD))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"passwordNueva\":\"" + nueva + "\"}");
	}

	private static String json(String actual, String nueva) {
		return "{\"passwordActual\":\"" + actual + "\",\"passwordNueva\":\"" + nueva + "\"}";
	}

}
