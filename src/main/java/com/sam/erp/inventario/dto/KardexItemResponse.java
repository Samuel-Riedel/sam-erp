package com.sam.erp.inventario.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.sam.erp.inventario.TipoMovimiento;

/**
 * One kardex line as shown in the history screen: what moved, how much, for
 * which customer, who recorded it and when (Honduras time).
 *
 * @param codigoCliente null when the movement has no customer
 * @param cliente       customer name, null when there is none
 */
public record KardexItemResponse(
		Long id,
		OffsetDateTime fechaMovimiento,
		TipoMovimiento tipoMovimiento,
		String codigoSku,
		String producto,
		int cantidad,
		String motivo,
		String codigoCliente,
		String cliente,
		String registradoPor,
		String registradoPorNombre,
		LocalDate fechaProximaRecompra,
		boolean alertaRecompraAtendida) {
}
