package com.sam.erp.inventario.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * New product. There is no stock field on purpose: a product starts at 0 and
 * stock only enters through an ENTRADA movement, so the kardex stays complete.
 */
public record CrearProductoRequest(
		@NotBlank @Size(max = 150) String nombre,
		@Size(max = 100) String presentacion,
		@NotNull @Min(0) @Max(1_000_000) Integer stockMinimo,
		Long categoriaId) {
}
