package com.sam.erp.config;

/** The requested record does not exist. Answered as 404 by {@link GlobalExceptionHandler}. */
public class RecursoNoEncontradoException extends RuntimeException {

	public RecursoNoEncontradoException(String mensaje) {
		super(mensaje);
	}

}
