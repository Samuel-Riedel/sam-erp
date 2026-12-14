package com.sam.erp.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.sam.erp.usuarios.NombreUsuario;

/**
 * Login data. The username ignores upper/lower case and surrounding spaces:
 * "Enrique" logs in to the account {@code enrique}.
 */
public record LoginRequest(
		@NotBlank @Size(max = 50) String username,
		@NotBlank @Size(max = 128) String password) {

	public LoginRequest {
		username = NombreUsuario.normalizar(username);
	}

	@Override
	public String toString() {
		// Keeps the password out of logs and error messages.
		return "LoginRequest[username=" + username + "]";
	}

}
