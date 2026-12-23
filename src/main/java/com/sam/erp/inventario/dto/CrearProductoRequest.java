package com.sam.erp.inventario.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * New product. It is always created with stock 0: stock only enters through an
 * ENTRADA movement, so the kardex stays complete.
 *
 * @param stockInicial optional; above 0, the server records that ENTRADA itself,
 *        with the reason "Stock inicial", in the same transaction
 */
public record CrearProductoRequest(
		@NotBlank @Size(max = 150) String nombre,
		@Size(max = 100) String presentacion,
		@NotNull @Min(0) @Max(1_000_000) Integer stockMinimo,
		Long categoriaId,
		@Min(0) @Max(1_000_000) Integer stockInicial) {
}
