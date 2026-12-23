package com.sam.erp.inventario.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Full replacement of a product's details (PUT). Stock cannot be changed here:
 * only stock movements change it.
 *
 * @param activo false hides the product from day-to-day lists; products are never
 *               deleted because the kardex points to them
 */
public record ActualizarProductoRequest(
		@NotBlank @Size(max = 150) String nombre,
		@Size(max = 100) String presentacion,
		@NotNull @Min(0) @Max(1_000_000) Integer stockMinimo,
		@NotNull Boolean activo,
		Long categoriaId) {
}
