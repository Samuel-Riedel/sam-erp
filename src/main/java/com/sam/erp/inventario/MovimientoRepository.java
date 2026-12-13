package com.sam.erp.inventario;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Kardex access. Movements are only ever inserted, and only their
 * alerta_recompra_atendida flag may change; the database rejects deletes.
 */
public interface MovimientoRepository extends JpaRepository<MovimientoInventario, Long> {

	List<MovimientoInventario> findByProductoIdOrderByFechaMovimientoDesc(Long productoId);

}
