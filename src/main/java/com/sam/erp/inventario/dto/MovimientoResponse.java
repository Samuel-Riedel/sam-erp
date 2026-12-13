package com.sam.erp.inventario.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.sam.erp.inventario.MovimientoInventario;
import com.sam.erp.inventario.TipoMovimiento;

/**
 * A recorded stock movement.
 *
 * @param stockResultante        product stock right after this movement
 * @param fechaProximaRecompra   Honduras date the customer is expected to buy again (sales to a customer only)
 * @param registradoPor          username of who recorded it
 */
public record MovimientoResponse(
		Long id,
		Long productoId,
		String codigoSku,
		String producto,
		Long clienteId,
		String registradoPor,
		TipoMovimiento tipoMovimiento,
		int cantidad,
		String motivo,
		LocalDate fechaProximaRecompra,
		int stockResultante,
		OffsetDateTime fechaMovimiento) {

	public static MovimientoResponse from(MovimientoInventario m) {
		return new MovimientoResponse(
				m.getId(),
				m.getProducto().getId(),
				m.getProducto().getCodigoSku(),
				m.getProducto().getNombre(),
				m.getClienteId(),
				m.getUsuario().getUsername(),
				m.getTipoMovimiento(),
				m.getCantidad(),
				m.getMotivo(),
				m.getFechaProximaRecompra(),
				m.getProducto().getStockActual(),
				m.getFechaMovimiento());
	}

}
