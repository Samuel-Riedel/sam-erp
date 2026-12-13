package com.sam.erp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SamErpApplicationTests {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void contextLoads() {
	}

	@Test
	void jvmRunsOnHondurasTime() {
		assertThat(TimeZone.getDefault().getID()).isEqualTo(SamErpApplication.ZONA_HORARIA);
		assertThat(ZonedDateTime.now().getOffset()).isEqualTo(ZoneOffset.ofHours(-6));
	}

	@Test
	void databaseSessionRunsOnHondurasTime() {
		// The test container's server runs on UTC; the session must still be
		// on Honduras time, because the driver passes on the JVM's timezone.
		String sessionTimezone = jdbcTemplate.queryForObject("SHOW TIMEZONE", String.class);
		Integer offsetHours = jdbcTemplate.queryForObject(
				"SELECT EXTRACT(TIMEZONE FROM now())::int / 3600", Integer.class);

		assertThat(ZoneId.of(sessionTimezone)).isEqualTo(ZoneId.of(SamErpApplication.ZONA_HORARIA));
		assertThat(offsetHours).isEqualTo(-6);
	}

}
