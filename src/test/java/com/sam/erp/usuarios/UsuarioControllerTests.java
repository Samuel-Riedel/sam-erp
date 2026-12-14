package com.sam.erp.usuarios;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.sam.erp.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class UsuarioControllerTests {

	private static final String PASSWORD = "clave-de-prueba-123";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private Usuario superUser;
	private Usuario admin;
	private Usuario otroAdmin;
	private Usuario operadora;

	@BeforeEach
	void crearCuentas() {
		usuarioRepository.deleteAll();
		superUser = guardar("Samuel", "samuel", Rol.SUPER_USER);
		admin = guardar("Carlos", "carlos", Rol.ADMIN);
		otroAdmin = guardar("Ana", "ana", Rol.ADMIN);
		operadora = guardar("María", "maria", Rol.USER);
	}

	// --- GET /api/usuarios -------------------------------------------------------

	@Test
	void adminListsAllAccountsSortedByNameWithoutHashes() throws Exception {
		mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, bearer("carlos")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(4)))
				.andExpect(jsonPath("$[0].nombre").value("Ana"))
				.andExpect(jsonPath("$[3].nombre").value("Samuel"))
				.andExpect(content().string(not(containsString("password"))))
				.andExpect(content().string(not(containsString("$2a$"))));
	}

	@Test
	void userCannotListAccounts() throws Exception {
		mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, bearer("maria")))
				.andExpect(status().isForbidden());
	}

	// --- POST /api/usuarios ------------------------------------------------------

	@Test
	void adminCreatesUserAccountThatCanLogIn() throws Exception {
		mvc.perform(crear("carlos", "Rosa", "rosa", "otra-clave-456", "USER"))
				.andExpect(status().isCreated())
				.andExpect(header().string(HttpHeaders.LOCATION, containsString("/api/usuarios/")))
				.andExpect(jsonPath("$.username").value("rosa"))
				.andExpect(jsonPath("$.rol").value("USER"))
				.andExpect(jsonPath("$.activo").value(true))
				.andExpect(jsonPath("$.creadoEn").value(endsWith("-06:00")))
				.andExpect(jsonPath("$.password").doesNotExist());

		mvc.perform(login("rosa", "otra-clave-456")).andExpect(status().isOk());
	}

	@Test
	void usernameTypedWithCapitalsIsSavedInLowercase() throws Exception {
		mvc.perform(crear("carlos", "Enrique", " Enrique ", "otra-clave-456", "USER"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.username").value("enrique"));

		mvc.perform(login("ENRIQUE", "otra-clave-456")).andExpect(status().isOk());
	}

	@Test
	void sameUsernameWithOtherCapitalsGets409() throws Exception {
		mvc.perform(crear("carlos", "Otra María", "Maria", PASSWORD, "USER"))
				.andExpect(status().isConflict());
	}

	@Test
	void adminCannotCreateAdminOrSuperUser() throws Exception {
		mvc.perform(crear("carlos", "Pedro", "pedro", PASSWORD, "ADMIN"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.title").value("Acción no permitida"));
		mvc.perform(crear("carlos", "Pedro", "pedro", PASSWORD, "SUPER_USER"))
				.andExpect(status().isForbidden());

		org.assertj.core.api.Assertions.assertThat(usuarioRepository.existsByUsername("pedro")).isFalse();
	}

	@Test
	void superUserCreatesAdmin() throws Exception {
		mvc.perform(crear("samuel", "Pedro", "pedro", PASSWORD, "ADMIN"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.rol").value("ADMIN"));
	}

	@Test
	void duplicateUsernameGets409() throws Exception {
		mvc.perform(crear("carlos", "Otra María", "maria", PASSWORD, "USER"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value(containsString("maria")));
	}

	@Test
	void invalidDataGets400() throws Exception {
		mvc.perform(crear("carlos", "Rosa", "Rosa Mayúscula", PASSWORD, "USER"))   // bad username
				.andExpect(status().isBadRequest());
		mvc.perform(crear("carlos", "Rosa", "rosa", "corta", "USER"))               // short password
				.andExpect(status().isBadRequest());
		mvc.perform(crear("carlos", "", "rosa", PASSWORD, "USER"))                  // empty name
				.andExpect(status().isBadRequest());
		mvc.perform(crear("carlos", "Rosa", "rosa", PASSWORD, "JEFE"))              // unknown role
				.andExpect(status().isBadRequest());
	}

	// --- email ----------------------------------------------------------------------

	@Test
	void accountCreatedWithEmailSavesItInLowercaseAndCanLogInWithIt() throws Exception {
		mvc.perform(crearConEmail("carlos", "Rosa", "rosa", " Rosa@Correo.EXAMPLE ", "otra-clave-456", "USER"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.email").value("rosa@correo.example"));

		mvc.perform(login("rosa@correo.example", "otra-clave-456")).andExpect(status().isOk());
		mvc.perform(login("rosa", "otra-clave-456")).andExpect(status().isOk());
	}

	@Test
	void accountCreatedWithoutOrWithEmptyEmailHasNone() throws Exception {
		mvc.perform(crear("carlos", "Rosa", "rosa", PASSWORD, "USER"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.email").value(nullValue()));
		mvc.perform(crearConEmail("carlos", "Luis", "luis", "   ", PASSWORD, "USER"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.email").value(nullValue()));
	}

	@Test
	void emailAlreadyUsedWithOtherCapitalsGets409() throws Exception {
		ponerEmail(operadora, "maria@correo.example");

		mvc.perform(crearConEmail("carlos", "Rosa", "rosa", "MARIA@correo.example", PASSWORD, "USER"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value(containsString("maria@correo.example")));
		org.assertj.core.api.Assertions.assertThat(usuarioRepository.existsByUsername("rosa")).isFalse();

		mvc.perform(email("carlos", admin.getId(), "Maria@Correo.example"))
				.andExpect(status().isConflict());
	}

	@Test
	void invalidEmailGets400() throws Exception {
		for (String malo : new String[] { "rosa", "rosa@", "@correo.example", "rosa@correo", "ro sa@correo.example",
				"rosa@@correo.example", "rosa@correo.example" + "x".repeat(250) }) {
			mvc.perform(crearConEmail("carlos", "Rosa", "rosa", malo, PASSWORD, "USER"))
					.andExpect(status().isBadRequest());
			mvc.perform(email("carlos", operadora.getId(), malo))
					.andExpect(status().isBadRequest());
		}
	}

	@Test
	void adminSetsChangesAndRemovesAUsersEmail() throws Exception {
		mvc.perform(email("carlos", operadora.getId(), "Maria@Correo.example"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("maria@correo.example"));
		mvc.perform(login("maria@correo.example", PASSWORD)).andExpect(status().isOk());

		mvc.perform(email("carlos", operadora.getId(), "maria.nueva@correo.example"))
				.andExpect(status().isOk());
		mvc.perform(login("maria@correo.example", PASSWORD)).andExpect(status().isUnauthorized());
		mvc.perform(login("maria.nueva@correo.example", PASSWORD)).andExpect(status().isOk());

		mvc.perform(email("carlos", operadora.getId(), ""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value(nullValue()));
		mvc.perform(login("maria.nueva@correo.example", PASSWORD)).andExpect(status().isUnauthorized());
		mvc.perform(login("maria", PASSWORD)).andExpect(status().isOk());
	}

	@Test
	void savingTheSameEmailAgainIsNotAConflict() throws Exception {
		ponerEmail(operadora, "maria@correo.example");

		mvc.perform(email("carlos", operadora.getId(), "maria@correo.example"))
				.andExpect(status().isOk());
	}

	@Test
	void adminChangesOwnEmailButNotOtherAdminsOrTheSuperUsers() throws Exception {
		mvc.perform(email("carlos", admin.getId(), "carlos@correo.example"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("carlos@correo.example"));

		mvc.perform(email("carlos", otroAdmin.getId(), "ana@correo.example"))
				.andExpect(status().isForbidden());
		mvc.perform(email("carlos", superUser.getId(), "samuel@correo.example"))
				.andExpect(status().isForbidden());
		mvc.perform(email("samuel", otroAdmin.getId(), "ana@correo.example"))
				.andExpect(status().isOk());
	}

	@Test
	void changingTheEmailKeepsSessionsOpen() throws Exception {
		String tokenMaria = bearer("maria");

		mvc.perform(email("carlos", operadora.getId(), "maria@correo.example")).andExpect(status().isOk());

		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, tokenMaria))
				.andExpect(status().isOk());
	}

	@Test
	void userCannotChangeEmailsAndUnknownAccountGets404() throws Exception {
		mvc.perform(email("maria", operadora.getId(), "maria@correo.example"))
				.andExpect(status().isForbidden());
		mvc.perform(email("carlos", 999_999L, "nadie@correo.example"))
				.andExpect(status().isNotFound());
	}

	// --- PATCH /api/usuarios/{id}/estado -------------------------------------------

	@Test
	void deactivatedUserLosesAccessAtOnceAndCanBeReactivated() throws Exception {
		String tokenMaria = bearer("maria");
		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, tokenMaria))
				.andExpect(status().isOk());

		mvc.perform(estado("carlos", operadora.getId(), false))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.activo").value(false));

		// the token she already had stops working right away, everywhere
		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, tokenMaria))
				.andExpect(status().isUnauthorized());
		mvc.perform(login("maria", PASSWORD)).andExpect(status().isUnauthorized());

		mvc.perform(estado("carlos", operadora.getId(), true))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.activo").value(true));
		mvc.perform(login("maria", PASSWORD)).andExpect(status().isOk());
	}

	@Test
	void adminCannotChangeOtherAdminsOrTheSuperUser() throws Exception {
		mvc.perform(estado("carlos", otroAdmin.getId(), false)).andExpect(status().isForbidden());
		mvc.perform(estado("carlos", superUser.getId(), false)).andExpect(status().isForbidden());
	}

	@Test
	void superUserCanDeactivateAnAdmin() throws Exception {
		mvc.perform(estado("samuel", admin.getId(), false))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.activo").value(false));
	}

	@Test
	void nobodyCanDeactivateTheirOwnAccount() throws Exception {
		mvc.perform(estado("carlos", admin.getId(), false))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.detail").value("No puedes cambiar el estado de tu propia cuenta."));
		mvc.perform(estado("samuel", superUser.getId(), false)).andExpect(status().isForbidden());
	}

	@Test
	void unknownAccountGets404AndMissingFieldGets400() throws Exception {
		mvc.perform(estado("carlos", 999_999L, false)).andExpect(status().isNotFound());

		mvc.perform(patch("/api/usuarios/{id}/estado", operadora.getId())
				.header(HttpHeaders.AUTHORIZATION, bearer("carlos"))
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest());
	}

	// --- helpers -------------------------------------------------------------------

	private Usuario guardar(String nombre, String username, Rol rol) {
		return usuarioRepository.save(new Usuario(nombre, username, passwordEncoder.encode(PASSWORD), rol));
	}

	private String bearer(String username) throws Exception {
		String body = mvc.perform(login(username, PASSWORD))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return "Bearer " + JsonPath.read(body, "$.token");
	}

	private static MockHttpServletRequestBuilder login(String username, String password) {
		return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password));
	}

	private MockHttpServletRequestBuilder crear(String actor, String nombre, String username, String password,
			String rol) throws Exception {
		return post("/api/usuarios")
				.header(HttpHeaders.AUTHORIZATION, bearer(actor))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"%s\",\"username\":\"%s\",\"password\":\"%s\",\"rol\":\"%s\"}"
						.formatted(nombre, username, password, rol));
	}

	private MockHttpServletRequestBuilder crearConEmail(String actor, String nombre, String username, String email,
			String password, String rol) throws Exception {
		return post("/api/usuarios")
				.header(HttpHeaders.AUTHORIZATION, bearer(actor))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"%s\",\"username\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"rol\":\"%s\"}"
						.formatted(nombre, username, email, password, rol));
	}

	private MockHttpServletRequestBuilder email(String actor, Long id, String email) throws Exception {
		return patch("/api/usuarios/{id}/email", id)
				.header(HttpHeaders.AUTHORIZATION, bearer(actor))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\"}".formatted(email));
	}

	private void ponerEmail(Usuario usuario, String email) {
		usuario.setEmail(email);
		usuarioRepository.save(usuario);
	}

	private MockHttpServletRequestBuilder estado(String actor, Long id, boolean activo) throws Exception {
		return patch("/api/usuarios/{id}/estado", id)
				.header(HttpHeaders.AUTHORIZATION, bearer(actor))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"activo\":%s}".formatted(activo));
	}

}
