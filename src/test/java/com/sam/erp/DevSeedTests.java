package com.sam.erp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Checks the development test data loaded by Flyway with the "dev" profile. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("dev")
class DevSeedTests {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void loadsOneAccountPerRoleWithBcryptHashes() {
		List<Map<String, Object>> users = jdbcTemplate.queryForList(
				"SELECT username, rol, password_hash FROM usuarios ORDER BY id");

		assertThat(users).extracting(u -> u.get("rol"))
				.containsExactly("SUPER_USER", "ADMIN", "USER");
		assertThat(users).extracting(u -> (String) u.get("password_hash"))
				.allMatch(hash -> hash.startsWith("$2a$10$") && hash.length() == 60);
	}

	@Test
	void loadsFiveProductsAndThreeCustomersWithGeneratedCodes() {
		assertThat(jdbcTemplate.queryForList("SELECT codigo_sku FROM productos ORDER BY id", String.class))
				.containsExactly("PROD-0001", "PROD-0002", "PROD-0003", "PROD-0004", "PROD-0005");
		assertThat(jdbcTemplate.queryForList(
				"SELECT frecuencia_recompra_dias FROM clientes ORDER BY id", Integer.class))
				.containsExactly(15, 30, 45);
	}

	@Test
	void stockMatchesTheKardexForEveryProduct() {
		Integer mismatches = jdbcTemplate.queryForObject("""
				SELECT count(*) FROM productos p
				WHERE p.stock_actual <> (
				    SELECT coalesce(sum(CASE WHEN m.tipo_movimiento = 'ENTRADA'
				                             THEN m.cantidad ELSE -m.cantidad END), 0)
				    FROM movimientos_inventario m WHERE m.producto_id = p.id)
				""", Integer.class);

		assertThat(mismatches).isZero();
	}

	@Test
	void leavesTwoPendingRepurchasesOneDueTomorrowOneOverdue() {
		LocalDate todayInHonduras = LocalDate.now(ZoneId.of(SamErpApplication.ZONA_HORARIA));

		List<LocalDate> due = jdbcTemplate.queryForList("""
				SELECT fecha_proxima_recompra FROM movimientos_inventario
				WHERE alerta_recompra_atendida = FALSE AND fecha_proxima_recompra IS NOT NULL
				ORDER BY fecha_proxima_recompra
				""", LocalDate.class);

		assertThat(due).containsExactly(todayInHonduras.minusDays(2), todayInHonduras.plusDays(1));
	}

}
