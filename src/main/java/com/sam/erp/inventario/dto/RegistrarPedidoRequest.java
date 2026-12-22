package com.sam.erp.inventario.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.sam.erp.clientes.dto.CrearClienteRequest;
import com.sam.erp.inventario.TipoMovimiento;

/**
 * Several products in one go: a sale of many products to one customer, or one
 * delivery from a supplier. Each line becomes its own kardex movement, but all
 * of them are saved together or none is. As in {@link RegistrarMovimientoRequest},
 * the user always comes from the login token.
 *
 * @param clienteId optional; on a SALIDA it starts the repurchase cycle of every product sold
 * @param clienteNuevo optional, instead of clienteId: a customer registered together with the sale
 * @param motivo    optional free text, copied to every movement
 * @param lineas    1 to 100 products, each at most once
 */
public record RegistrarPedidoRequest(
		@NotNull TipoMovimiento tipoMovimiento,
		Long clienteId,
		@Size(max = 255) String motivo,
		@NotEmpty @Size(max = 100) List<@Valid @NotNull Linea> lineas,
		@Valid CrearClienteRequest clienteNuevo) {

	/** One product of the order and how many units. */
	public record Linea(
			@NotNull Long productoId,
			@NotNull @Min(1) @Max(1_000_000) Integer cantidad) {
	}

}
