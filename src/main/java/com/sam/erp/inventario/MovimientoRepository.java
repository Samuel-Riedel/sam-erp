package com.sam.erp.inventario;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Kardex access. Movements are only ever inserted, and only their
 * alerta_recompra_atendida flag may change; the database rejects deletes.
 */
public interface MovimientoRepository extends JpaRepository<MovimientoInventario, Long> {

	List<MovimientoInventario> findByProductoIdOrderByFechaMovimientoDesc(Long productoId);

	/**
	 * Closes every open repurchase reminder for one customer and product
	 * (business rule 4), so a new sale leaves only its own, newer reminder.
	 * Changes only alerta_recompra_atendida, which the kardex trigger allows.
	 *
	 * @return how many reminders were closed
	 */
	@Modifying(flushAutomatically = true)
	@Query("""
			update MovimientoInventario m
			set m.alertaRecompraAtendida = true
			where m.clienteId = :clienteId
			  and m.producto.id = :productoId
			  and m.alertaRecompraAtendida = false
			  and m.fechaProximaRecompra is not null
			""")
	int cerrarAlertasPendientes(@Param("clienteId") Long clienteId, @Param("productoId") Long productoId);

	/**
	 * Repurchase cycle and status of a customer. A plain SQL read for now; it
	 * moves to the Cliente entity and repository in task 4.1.
	 */
	// aliases are quoted because PostgreSQL would otherwise lowercase them
	@Query(value = """
			SELECT frecuencia_recompra_dias AS "frecuenciaRecompraDias", activo AS "activo"
			FROM clientes WHERE id = :id
			""", nativeQuery = true)
	Optional<DatosRecompraCliente> buscarDatosRecompraCliente(@Param("id") Long clienteId);

	/** What a sale needs to know about the customer. */
	interface DatosRecompraCliente {

		Integer getFrecuenciaRecompraDias();

		Boolean getActivo();

	}

}
