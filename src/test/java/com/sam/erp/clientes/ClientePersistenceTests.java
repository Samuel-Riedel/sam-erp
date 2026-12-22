package com.sam.erp.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.sam.erp.TestcontainersConfiguration;

/**
 * Task 4.1: the Cliente entity against the real schema (PostgreSQL 16 in
 * Testcontainers).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ClientePersistenceTests {

	@Autowired
	private ClienteRepository clienteRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void vaciarTablas() {
		jdbcTemplate.execute(
				"TRUNCATE movimientos_inventario, productos, clientes, usuarios RESTART IDENTITY CASCADE");
	}

	@Test
	void newCustomerGetsCodeAndCreationTimeFromTheDatabaseAndDefaultCycleOf30() {
		Cliente cliente = clienteRepository.save(
				new Cliente("Pulpería La Esperanza", "+504 9876-5432", TipoCliente.MAYORISTA, null, "Col. Kennedy", null));

		assertThat(cliente.getCodigoCliente()).isEqualTo("CLI-0001");
		assertThat(cliente.getCreadoEn()).isNotNull();
		assertThat(cliente.getFrecuenciaRecompraDias()).isEqualTo(30);
		assertThat(cliente.isActivo()).isTrue();
		assertThat(clienteRepository.findByCodigoCliente("CLI-0001")).isPresent();
	}

	@Test
	void codesFollowTheIdAndCannotBeChangedFromJava() {
		clienteRepository.save(new Cliente("Juan", null, TipoCliente.DETALLE, 15, null, null));
		Cliente segundo = clienteRepository.save(new Cliente("Hotel", null, TipoCliente.MAYORISTA, 45, null, null));

		segundo.setNombre("Hotel Los Pinos");
		clienteRepository.saveAndFlush(segundo);

		assertThat(jdbcTemplate.queryForList(
				"SELECT codigo_cliente || ' ' || nombre || ' ' || frecuencia_recompra_dias FROM clientes ORDER BY id",
				String.class)).containsExactly("CLI-0001 Juan 15", "CLI-0002 Hotel Los Pinos 45");
	}

	@Test
	void searchMatchesNamePhoneOrCodeInAnyCaseAndHidesInactiveByDefault() {
		clienteRepository.save(new Cliente("Juan Pérez", "+504 9000-1111", TipoCliente.DETALLE, null, null, null));
		clienteRepository.save(new Cliente("Pulpería La Esperanza", "+504 9000-2222", TipoCliente.MAYORISTA, 15, null, null));
		Cliente inactivo = new Cliente("Juana Inactiva", null, TipoCliente.DETALLE, null, null, null);
		inactivo.setActivo(false);
		clienteRepository.save(inactivo);

		assertThat(nombres("%juan%", false)).containsExactly("Juan Pérez");
		assertThat(nombres("%juan%", true)).containsExactly("Juan Pérez", "Juana Inactiva");
		assertThat(nombres("%2222%", false)).containsExactly("Pulpería La Esperanza");
		assertThat(nombres("%cli-0001%", false)).containsExactly("Juan Pérez");
		assertThat(nombres(null, false)).containsExactly("Juan Pérez", "Pulpería La Esperanza");
	}

	@Test
	void databaseRejectsUnknownTypeAndZeroCycleEvenWithoutJavaChecks() {
		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO clientes (nombre, tipo_cliente) VALUES ('X', 'VIP')"))
				.isInstanceOf(DataAccessException.class)
				.hasStackTraceContaining("ck_clientes_tipo_cliente");
		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO clientes (nombre, tipo_cliente, frecuencia_recompra_dias) VALUES ('X', 'DETALLE', 0)"))
				.isInstanceOf(DataAccessException.class)
				.hasStackTraceContaining("ck_clientes_frecuencia");
	}

	private java.util.List<String> nombres(String patron, boolean incluirInactivos) {
		return clienteRepository.buscar(patron, patron, null, incluirInactivos).stream().map(Cliente::getNombre).toList();
	}

}
