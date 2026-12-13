package com.sam.erp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Checks that Flyway builds the MVP schema from scratch on an empty PostgreSQL 16. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class FlywayMigrationTests {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void v1IsAppliedSuccessfully() {
		List<String> applied = jdbcTemplate.queryForList(
				"SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank",
				String.class);

		assertThat(applied).contains("1");
	}

	@Test
	void createsTheFourMvpTables() {
		List<String> tables = jdbcTemplate.queryForList(
				"SELECT table_name FROM information_schema.tables "
						+ "WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'",
				String.class);

		assertThat(tables).containsExactlyInAnyOrder(
				"usuarios", "productos", "clientes", "movimientos_inventario");
	}

	@Test
	void loadsNoTestDataOutsideTheDevProfile() {
		Integer users = jdbcTemplate.queryForObject("SELECT count(*) FROM usuarios", Integer.class);

		assertThat(users).isZero();
	}

	@Test
	void installsTheImmutableKardexTrigger() {
		Integer triggers = jdbcTemplate.queryForObject(
				"SELECT count(*) FROM pg_trigger WHERE tgname = 'trg_movimientos_inmutables'",
				Integer.class);

		assertThat(triggers).isEqualTo(1);
	}

}
