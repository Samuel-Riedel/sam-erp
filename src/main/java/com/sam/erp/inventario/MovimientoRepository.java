package com.sam.erp.inventario;

import java.util.List;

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
			where m.cliente.id = :clienteId
			  and m.producto.id = :productoId
			  and m.alertaRecompraAtendida = false
			  and m.fechaProximaRecompra is not null
			""")
	int cerrarAlertasPendientes(@Param("clienteId") Long clienteId, @Param("productoId") Long productoId);

}
