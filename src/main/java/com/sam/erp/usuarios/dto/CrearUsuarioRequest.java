package com.sam.erp.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.sam.erp.usuarios.Rol;

/**
 * New account.
 *
 * @param username 3-50 characters: lowercase letters, digits, dot, dash or underscore
 * @param password 8-72 characters (72 is the most BCrypt can use)
 */
public record CrearUsuarioRequest(
		@NotBlank @Size(max = 100) String nombre,
		@NotBlank @Pattern(regexp = "^[a-z0-9._-]{3,50}$",
				message = "debe tener 3 a 50 caracteres: minúsculas, números, punto, guion o guion bajo")
		String username,
		@NotBlank @Size(min = 8, max = 72) String password,
		@NotNull Rol rol) {

	@Override
	public String toString() {
		// Keeps the password out of logs and error messages.
		return "CrearUsuarioRequest[nombre=" + nombre + ", username=" + username + ", rol=" + rol + "]";
	}

}
