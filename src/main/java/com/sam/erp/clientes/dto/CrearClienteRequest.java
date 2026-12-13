package com.sam.erp.clientes.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.sam.erp.clientes.TipoCliente;

/**
 * New customer. The code (CLI-0001) is assigned by the database.
 *
 * @param telefono               digits, spaces, +, - and parentheses, e.g. "+504 9876-5432"
 * @param frecuenciaRecompraDias days between purchases, 1 to 365; leave it out for 30
 */
public record CrearClienteRequest(
		@NotBlank @Size(max = 150) String nombre,
		@Size(max = 30) @Pattern(regexp = "^[0-9 +()\\-]*$", message = "solo números, espacios, +, - y paréntesis") String telefono,
		@NotNull TipoCliente tipoCliente,
		@Min(1) @Max(365) Integer frecuenciaRecompraDias,
		@Size(max = 255) String direccion,
		@Size(max = 2000) String notas) {
}
