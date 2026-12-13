package com.sam.erp.config;

/**
 * A business rule forbids this action for this user, even though their role
 * reaches the endpoint (e.g. an ADMIN trying to create another ADMIN). Answered as 403.
 */
public class AccionNoPermitidaException extends RuntimeException {

	public AccionNoPermitidaException(String mensaje) {
		super(mensaje);
	}

}
