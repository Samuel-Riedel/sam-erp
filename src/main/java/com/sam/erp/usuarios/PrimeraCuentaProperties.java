package com.sam.erp.usuarios;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The very first account of a new installation ("sam.primera-cuenta.*"), read from the
 * environment: SAM_PRIMERA_CUENTA_USERNAME, SAM_PRIMERA_CUENTA_NOMBRE and
 * SAM_PRIMERA_CUENTA_PASSWORD. Only used while the database has no accounts at all
 * (see {@link PrimeraCuentaInicializador}); remove them from .env.prod afterwards.
 */
@ConfigurationProperties("sam.primera-cuenta")
public record PrimeraCuentaProperties(String username, String nombre, String password) {

	boolean vacia() {
		return estaVacio(username) && estaVacio(nombre) && estaVacio(password);
	}

	private static boolean estaVacio(String valor) {
		return valor == null || valor.isBlank();
	}

	@Override
	public String toString() {
		// Keeps the password out of logs and error messages.
		return "PrimeraCuentaProperties[username=" + username + ", nombre=" + nombre + "]";
	}

}
