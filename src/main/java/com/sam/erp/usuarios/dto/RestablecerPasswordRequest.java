package com.sam.erp.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * An ADMIN or SUPER_USER sets a new password for someone else's account
 * (e.g. a forgotten password or a lost phone).
 *
 * @param passwordNueva 8-72 characters (72 is the most BCrypt can use)
 */
public record RestablecerPasswordRequest(@NotBlank @Size(min = 8, max = 72) String passwordNueva) {

	@Override
	public String toString() {
		// Keeps the password out of logs and error messages.
		return "RestablecerPasswordRequest[***]";
	}

}
