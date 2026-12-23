package com.sam.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Checks that Flyway builds the MVP schema from scratch on an empty PostgreSQL 16. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class FlywayMigrationTests {

	private static final String INSERTAR_USUARIO =
			"INSERT INTO usuarios (nombre, username, email, password_hash, rol) VALUES ('Prueba', ?, ?, 'x', 'USER')";

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void v1IsAppliedSuccessfully() {
		List<String> applied = jdbcTemplate.queryForList(
				"SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank",
				String.class);

		assertThat(applied).contains("1", "2", "3", "4", "5");
	}

	@Test
	void createsTheFourMvpTables() {
		List<String> tables = jdbcTemplate.queryForList(
				"SELECT table_name FROM information_schema.tables "
						+ "WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'",
				String.class);

		assertThat(tables).containsExactlyInAnyOrder(
				"usuarios", "productos", "clientes", "movimientos_inventario", "categorias", "producto_imagenes");
	}

	@Test
	void loadsNoTestDataOutsideTheDevProfile() {
		Integer users = jdbcTemplate.queryForObject("SELECT count(*) FROM usuarios", Integer.class);

		assertThat(users).isZero();
	}

	@Test
	@Transactional   // rolled back: leaves usuarios empty for the other tests
	void emailMustBeLowercase() {
		assertThatThrownBy(() -> jdbcTemplate.update(INSERTAR_USUARIO, "ana", "Ana@Correo.example"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_usuarios_email_minusculas");
	}

	@Test
	@Transactional
	void usernameCannotContainAnAtSign() {
		assertThatThrownBy(() -> jdbcTemplate.update(INSERTAR_USUARIO, "ana@correo.example", null))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ck_usuarios_username_sin_arroba");
	}

	@Test
	@Transactional
	void manyAccountsCanHaveNoEmail() {
		jdbcTemplate.update(INSERTAR_USUARIO, "ana", null);
		jdbcTemplate.update(INSERTAR_USUARIO, "luis", null);

		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM usuarios WHERE email IS NULL", Integer.class))
				.isEqualTo(2);
	}

	@Test
	void installsTheImmutableKardexTrigger() {
		Integer triggers = jdbcTemplate.queryForObject(
				"SELECT count(*) FROM pg_trigger WHERE tgname = 'trg_movimientos_inmutables'",
				Integer.class);

		assertThat(triggers).isEqualTo(1);
	}

}
