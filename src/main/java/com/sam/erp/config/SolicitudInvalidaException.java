package com.sam.erp.config;

/**
 * The request is well-formed but breaks a business rule (e.g. not enough stock,
 * inactive product). Answered as 400 by {@link GlobalExceptionHandler}.
 */
public class SolicitudInvalidaException extends RuntimeException {

	public SolicitudInvalidaException(String mensaje) {
		super(mensaje);
	}

}
