package com.sam.erp.usuarios.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.sam.erp.usuarios.EmailUsuario;

/**
 * Sets, changes or removes the email an account can log in with.
 *
 * @param email the new email, saved in lowercase. Empty or {@code null} removes it:
 *              the account then logs in with its username only
 */
public record CambiarEmailRequest(
		@Size(max = EmailUsuario.LONGITUD_MAXIMA)
		@Pattern(regexp = EmailUsuario.PATRON, message = EmailUsuario.MENSAJE_FORMATO)
		String email) {

	public CambiarEmailRequest {
		email = EmailUsuario.normalizar(email);
	}

}
