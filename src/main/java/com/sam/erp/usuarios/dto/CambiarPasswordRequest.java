package com.sam.erp.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Changing one's own password.
 *
 * @param passwordActual the current password, to prove it is really the owner
 * @param passwordNueva  8-72 characters (72 is the most BCrypt can use)
 */
public record CambiarPasswordRequest(
		@NotBlank @Size(max = 128) String passwordActual,
		@NotBlank @Size(min = 8, max = 72) String passwordNueva) {

	@Override
	public String toString() {
		// Keeps the passwords out of logs and error messages.
		return "CambiarPasswordRequest[***]";
	}

}
