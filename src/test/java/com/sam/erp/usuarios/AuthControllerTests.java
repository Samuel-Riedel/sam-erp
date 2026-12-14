package com.sam.erp.usuarios;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import com.jayway.jsonpath.JsonPath;
import com.sam.erp.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTests {

	private static final String PASSWORD = "clave-de-prueba-123";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@BeforeEach
	void crearUsuarios() {
		usuarioRepository.deleteAll();
		usuarioRepository.save(new Usuario("María", "maria", passwordEncoder.encode(PASSWORD), Rol.USER));
		Usuario inactivo = new Usuario("Ex empleado", "inactivo", passwordEncoder.encode(PASSWORD), Rol.USER);
		inactivo.setActivo(false);
		usuarioRepository.save(inactivo);
	}

	@Test
	void loginWithCorrectPasswordReturnsTokenAndProfileWithoutHash() throws Exception {
		mvc.perform(login("maria", PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tipo").value("Bearer"))
				.andExpect(jsonPath("$.token").isNotEmpty())
				.andExpect(jsonPath("$.expiraEn").value(endsWith("-06:00")))
				.andExpect(jsonPath("$.usuario.username").value("maria"))
				.andExpect(jsonPath("$.usuario.rol").value("USER"))
				.andExpect(content().string(not(containsString("password"))))
				.andExpect(content().string(not(containsString("$2a$"))));
	}

	@Test
	void usernameIgnoresCaseAndSurroundingSpaces() throws Exception {
		for (String escrito : new String[] { "Maria", "MARIA", "  maria " }) {
			mvc.perform(login(escrito, PASSWORD))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.usuario.username").value("maria"));
		}
	}

	@Test
	void passwordStillMatchesCaseExactly() throws Exception {
		mvc.perform(login("Maria", PASSWORD.toUpperCase()))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void wrongPasswordUnknownUserAndInactiveAccountAllGetTheSame401() throws Exception {
		for (String[] credenciales : new String[][] {
				{ "maria", "incorrecta" }, { "nadie", PASSWORD }, { "inactivo", PASSWORD } }) {
			mvc.perform(login(credenciales[0], credenciales[1]))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.detail").value("Usuario o contraseña incorrectos, o cuenta inactiva."))
					.andExpect(jsonPath("$.token").doesNotExist());
		}
	}

	// --- login with email ----------------------------------------------------------

	@Test
	void emailLogsInIgnoringCaseAndSurroundingSpaces() throws Exception {
		ponerEmail("maria", "maria@correo.example");

		for (String escrito : new String[] { "maria@correo.example", "Maria@Correo.EXAMPLE", "  maria@correo.example " }) {
			mvc.perform(login(escrito, PASSWORD))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.usuario.username").value("maria"))
					.andExpect(jsonPath("$.usuario.email").value("maria@correo.example"));
		}
		// the username keeps working too
		mvc.perform(login("maria", PASSWORD)).andExpect(status().isOk());
	}

	@Test
	void emailLongerThanAUsernameCanLogIn() throws Exception {
		String largo = "maria.fernanda.de.los.angeles.lopez@correo-de-prueba.example";   // more than 50 characters
		ponerEmail("maria", largo);

		mvc.perform(login(largo, PASSWORD)).andExpect(status().isOk());
	}

	@Test
	void tokenFromEmailLoginWorksAndIsForTheUsername() throws Exception {
		ponerEmail("maria", "maria@correo.example");
		String body = mvc.perform(login("maria@correo.example", PASSWORD))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.read(body, "$.token")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("maria"))
				.andExpect(jsonPath("$.email").value("maria@correo.example"));
	}

	@Test
	void unknownEmailWrongPasswordAndInactiveAccountByEmailGetTheSame401() throws Exception {
		ponerEmail("maria", "maria@correo.example");
		ponerEmail("inactivo", "ex@correo.example");

		for (String[] credenciales : new String[][] {
				{ "nadie@correo.example", PASSWORD },
				{ "maria@correo.example", "incorrecta" },
				{ "ex@correo.example", PASSWORD } }) {
			mvc.perform(login(credenciales[0], credenciales[1]))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.detail").value("Usuario o contraseña incorrectos, o cuenta inactiva."))
					.andExpect(jsonPath("$.token").doesNotExist());
		}
	}

	@Test
	void accountWithoutEmailLogsInWithUsernameAndHasNullEmail() throws Exception {
		mvc.perform(login("maria", PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usuario.email").value(nullValue()));
	}

	@Test
	void emptyFieldsGet400() throws Exception {
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"\",\"password\":\"\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void meReturnsTheLoggedInAccount() throws Exception {
		String token = tokenDe("maria");

		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("maria"))
				.andExpect(jsonPath("$.nombre").value("María"))
				.andExpect(jsonPath("$.rol").value("USER"))
				.andExpect(jsonPath("$.passwordHash").doesNotExist());
	}

	@Test
	void meWithoutTokenOrWithForgedTokenGets401() throws Exception {
		mvc.perform(get("/api/auth/me"))
				.andExpect(status().isUnauthorized());

		String token = tokenDe("maria");
		String alterado = token.substring(0, token.length() - 4) + "AAAA";
		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + alterado))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void meGets401OnceTheAccountIsDeactivated() throws Exception {
		String token = tokenDe("maria");
		Usuario maria = usuarioRepository.findByUsername("maria").orElseThrow();
		maria.setActivo(false);
		usuarioRepository.save(maria);

		mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isUnauthorized());
	}

	private void ponerEmail(String username, String email) {
		Usuario usuario = usuarioRepository.findByUsername(username).orElseThrow();
		usuario.setEmail(email);
		usuarioRepository.save(usuario);
	}

	private String tokenDe(String username) throws Exception {
		String body = mvc.perform(login(username, PASSWORD))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.token");
	}

	private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder login(
			String username, String password) {
		return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password));
	}

}
