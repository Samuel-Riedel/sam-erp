package com.sam.erp.usuarios;

import java.util.Locale;

/**
 * The optional email of an account, used to log in instead of the username.
 * Emails are stored in lowercase, so "Ana@Gmail.com" and "ana@gmail.com" are
 * the same email. Usernames can never contain "@", which is how the login tells
 * one from the other ({@link #pareceEmail(String)}).
 */
public final class EmailUsuario {

	/**
	 * Accepted emails: the usual name@domain.tld shape, plain letters only (no
	 * accents), which covers Gmail, Outlook, Yahoo and company addresses.
	 */
	public static final String PATRON = "^[a-z0-9._%+-]+@[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}$";

	/** The longest email address allowed by the standard (RFC 5321). */
	public static final int LONGITUD_MAXIMA = 254;

	public static final String MENSAJE_FORMATO = "debe ser un email válido, por ejemplo nombre@gmail.com";

	private EmailUsuario() {
	}

	/**
	 * Trims surrounding spaces and lowercases the text ({@code Locale.ROOT}).
	 * Empty or blank means "no email" and becomes {@code null}.
	 */
	public static String normalizar(String email) {
		if (email == null || email.isBlank()) {
			return null;
		}
		return email.strip().toLowerCase(Locale.ROOT);
	}

	/** What was typed on the login screen is an email (not a username) when it contains "@". */
	public static boolean pareceEmail(String usuarioOEmail) {
		return usuarioOEmail != null && usuarioOEmail.indexOf('@') >= 0;
	}

}
