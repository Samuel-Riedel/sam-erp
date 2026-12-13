package com.sam.erp.inventario.dto;

import java.time.LocalDate;

/**
 * One row of the "Clientes por contactar" dashboard: a customer who is due, or
 * overdue, to buy a product again.
 *
 * @param movimientoId        id to send to PATCH /api/inventario/recompras/{movimientoId}/atender
 * @param fechaCompra         Honduras date of the last purchase
 * @param diasDesdeCompra     days since that purchase
 * @param diasRestantes       days until the expected repurchase; negative when overdue
 * @param estado              VENCIDA (overdue), HOY (due today) or PROXIMA (due within the window)
 */
public record RecompraPendienteResponse(
		Long movimientoId,
		Long clienteId,
		String codigoCliente,
		String cliente,
		String telefono,
		String tipoCliente,
		Long productoId,
		String codigoSku,
		String producto,
		String presentacion,
		int cantidad,
		LocalDate fechaCompra,
		LocalDate fechaProximaRecompra,
		long diasDesdeCompra,
		long diasRestantes,
		Estado estado) {

	public enum Estado {
		VENCIDA, HOY, PROXIMA
	}

}
