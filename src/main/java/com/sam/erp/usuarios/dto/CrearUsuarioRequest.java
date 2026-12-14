package com.sam.erp.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.sam.erp.usuarios.EmailUsuario;
import com.sam.erp.usuarios.NombreUsuario;
import com.sam.erp.usuarios.Rol;

/**
 * New account.
 *
 * @param username 3-50 characters: letters, digits, dot, dash or underscore. Saved in
 *                 lowercase ("Enrique" becomes {@code enrique}), surrounding spaces removed
 * @param email    optional: lets the person log in with it instead of the username.
 *                 Saved in lowercase; empty or missing means no email
 * @param password 8-72 characters (72 is the most BCrypt can use)
 */
public record CrearUsuarioRequest(
		@NotBlank @Size(max = 100) String nombre,
		@NotBlank @Pattern(regexp = "^[a-z0-9._-]{3,50}$",
				message = "debe tener 3 a 50 caracteres: minúsculas, números, punto, guion o guion bajo")
		String username,
		@Size(max = EmailUsuario.LONGITUD_MAXIMA)
		@Pattern(regexp = EmailUsuario.PATRON, message = EmailUsuario.MENSAJE_FORMATO)
		String email,
		@NotBlank @Size(min = 8, max = 72) String password,
		@NotNull Rol rol) {

	public CrearUsuarioRequest {
		username = NombreUsuario.normalizar(username);
		email = EmailUsuario.normalizar(email);
	}

	@Override
	public String toString() {
		// Keeps the password out of logs and error messages.
		return "CrearUsuarioRequest[nombre=" + nombre + ", username=" + username + ", email=" + email
				+ ", rol=" + rol + "]";
	}

}
