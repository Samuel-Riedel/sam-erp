package com.sam.erp.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.sam.erp.usuarios.EmailUsuario;
import com.sam.erp.usuarios.NombreUsuario;

/**
 * Login data.
 *
 * @param username the account's username <b>or</b> its email (text with "@" is
 *                 taken as an email). Upper/lower case and surrounding spaces are
 *                 ignored: "Enrique" logs in to {@code enrique}, "Ana@Gmail.com " to
 *                 the account with {@code ana@gmail.com}. The field keeps its name so
 *                 existing clients do not break
 * @param password case-sensitive
 */
public record LoginRequest(
		@NotBlank @Size(max = EmailUsuario.LONGITUD_MAXIMA) String username,
		@NotBlank @Size(max = 128) String password) {

	public LoginRequest {
		// same rule for both: emails are stored in lowercase too
		username = NombreUsuario.normalizar(username);
	}

	@Override
	public String toString() {
		// Keeps the password out of logs and error messages.
		return "LoginRequest[username=" + username + "]";
	}

}
