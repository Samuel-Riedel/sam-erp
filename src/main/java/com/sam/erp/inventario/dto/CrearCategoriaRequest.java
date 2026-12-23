package com.sam.erp.inventario.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** New category: a name and the three letters that start its product codes. */
public record CrearCategoriaRequest(
		@NotBlank @Size(max = 60) String nombre,
		@NotBlank @Pattern(regexp = "[A-Za-z]{3}", message = "deben ser 3 letras, sin tildes") String prefijo) {
}
