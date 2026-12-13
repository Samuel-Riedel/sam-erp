package com.sam.erp.clientes.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.sam.erp.clientes.TipoCliente;

/**
 * Full replacement of a customer's details (PUT). The code never changes.
 *
 * @param frecuenciaRecompraDias applies to future sales only; reminders already set keep their date
 * @param activo                 false hides the customer from lists and the repurchase dashboard;
 *                               customers are never deleted because the kardex points to them
 */
public record ActualizarClienteRequest(
		@NotBlank @Size(max = 150) String nombre,
		@Size(max = 30) @Pattern(regexp = "^[0-9 +()\\-]*$", message = "solo números, espacios, +, - y paréntesis") String telefono,
		@NotNull TipoCliente tipoCliente,
		@NotNull @Min(1) @Max(365) Integer frecuenciaRecompraDias,
		@Size(max = 255) String direccion,
		@Size(max = 2000) String notas,
		@NotNull Boolean activo) {
}
