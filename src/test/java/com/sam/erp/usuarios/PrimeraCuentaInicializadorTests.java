package com.sam.erp.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.sam.erp.TestcontainersConfiguration;
import com.sam.erp.usuarios.PrimeraCuentaInicializador.Resultado;

/** The first SUPER_USER of a new installation: created once, only on an empty database. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class PrimeraCuentaInicializadorTests {

	private static final String PASSWORD = "Una-clave-larga-123";

	@Autowired
	private PrimeraCuentaInicializador inicializador;

	@Autowired
	private UsuarioRepository usuarioRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private MockMvc mvc;

	@BeforeEach
	void baseDeDatosNueva() {
		jdbcTemplate.execute(
				"TRUNCATE movimientos_inventario, productos, clientes, usuarios RESTART IDENTITY CASCADE");
	}

	@Test
	void createsTheFirstSuperUserOnAnEmptyDatabaseAndItCanLogIn() throws Exception {
		Resultado resultado = inicializador.crearSiNoHayCuentas(
				new PrimeraCuentaProperties("samuel", "  Samuel Riedel ", PASSWORD));

		assertThat(resultado).isEqualTo(Resultado.CREADA);
		Usuario creada = usuarioRepository.findByUsername("samuel").orElseThrow();
		assertThat(creada.getRol()).isEqualTo(Rol.SUPER_USER);
		assertThat(creada.isActivo()).isTrue();
		assertThat(creada.getNombre()).isEqualTo("Samuel Riedel");
		assertThat(creada.getPasswordHash()).isNotEqualTo(PASSWORD);
		assertThat(passwordEncoder.matches(PASSWORD, creada.getPasswordHash())).isTrue();

		mvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"samuel\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isOk());
	}

	@Test
	void neverActsOnceAnyAccountExists() {
		usuarioRepository.save(new Usuario("María", "maria", passwordEncoder.encode("clave-de-maria"), Rol.USER));

		Resultado resultado = inicializador.crearSiNoHayCuentas(
				new PrimeraCuentaProperties("samuel", "Samuel", PASSWORD));

		assertThat(resultado).isEqualTo(Resultado.YA_HAY_CUENTAS);
		assertThat(usuarioRepository.count()).isEqualTo(1);
		assertThat(usuarioRepository.existsByUsername("samuel")).isFalse();
	}

	@Test
	void runningTwiceCreatesOnlyOneAccount() {
		PrimeraCuentaProperties datos = new PrimeraCuentaProperties("samuel", "Samuel", PASSWORD);

		assertThat(inicializador.crearSiNoHayCuentas(datos)).isEqualTo(Resultado.CREADA);
		assertThat(inicializador.crearSiNoHayCuentas(datos)).isEqualTo(Resultado.YA_HAY_CUENTAS);
		assertThat(usuarioRepository.count()).isEqualTo(1);
	}

	@Test
	void withoutVariablesItOnlyWarnsAndCreatesNothing() {
		assertThat(inicializador.crearSiNoHayCuentas(new PrimeraCuentaProperties(null, " ", "")))
				.isEqualTo(Resultado.SIN_DATOS);
		assertThat(usuarioRepository.count()).isZero();
	}

	@Test
	void badOrIncompleteValuesStopTheStartupWithoutCreatingAnything() {
		assertThatThrownBy(() -> inicializador.crearSiNoHayCuentas(
				new PrimeraCuentaProperties("samuel", "Samuel", "change-me")))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("SAM_PRIMERA_CUENTA_PASSWORD")
				.hasMessageNotContaining("change-me");
		assertThatThrownBy(() -> inicializador.crearSiNoHayCuentas(
				new PrimeraCuentaProperties("Samuel Admin", "Samuel", PASSWORD)))
				.hasMessageContaining("SAM_PRIMERA_CUENTA_USERNAME");
		assertThatThrownBy(() -> inicializador.crearSiNoHayCuentas(
				new PrimeraCuentaProperties("samuel", null, PASSWORD)))
				.hasMessageContaining("SAM_PRIMERA_CUENTA_NOMBRE");
		assertThatThrownBy(() -> inicializador.crearSiNoHayCuentas(
				new PrimeraCuentaProperties("samuel", "Samuel", "x".repeat(73))))
				.hasMessageContaining("SAM_PRIMERA_CUENTA_PASSWORD");

		assertThat(usuarioRepository.count()).isZero();
	}

	@Test
	void passwordNeverAppearsInToString() {
		assertThat(new PrimeraCuentaProperties("samuel", "Samuel", PASSWORD).toString())
				.contains("samuel")
				.doesNotContain(PASSWORD);
	}

}
