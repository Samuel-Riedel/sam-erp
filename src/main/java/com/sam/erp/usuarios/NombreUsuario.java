package com.sam.erp.usuarios;

import java.util.Locale;

/**
 * Usernames are stored in lowercase. People may still type "Enrique" or
 * " enrique " (phones often capitalize the first letter), so every username that
 * comes from a request goes through {@link #normalizar(String)} before it is
 * checked or looked up.
 */
public final class NombreUsuario {

	private NombreUsuario() {
	}

	/**
	 * Trims surrounding spaces and lowercases the text ({@code Locale.ROOT}, so the
	 * server language never changes the result). {@code null} stays {@code null} so
	 * the {@code @NotBlank} check can reject it.
	 */
	public static String normalizar(String username) {
		return username == null ? null : username.strip().toLowerCase(Locale.ROOT);
	}

}
