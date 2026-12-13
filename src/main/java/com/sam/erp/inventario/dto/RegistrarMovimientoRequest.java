package com.sam.erp.inventario.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.sam.erp.inventario.TipoMovimiento;

/**
 * A stock entry or exit. There is no user field on purpose: who recorded it is
 * always taken from the login token, so nobody can sign as someone else.
 *
 * @param clienteId optional; on a SALIDA it starts the customer's repurchase cycle
 * @param motivo    optional free text, e.g. "Compra a proveedor" or "Venta"
 */
public record RegistrarMovimientoRequest(
		@NotNull Long productoId,
		Long clienteId,
		@NotNull TipoMovimiento tipoMovimiento,
		@NotNull @Min(1) @Max(1_000_000) Integer cantidad,
		@Size(max = 255) String motivo) {
}
