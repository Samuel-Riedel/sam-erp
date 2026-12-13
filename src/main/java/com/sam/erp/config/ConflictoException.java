package com.sam.erp.config;

/** The request clashes with existing data, e.g. a duplicate username. Answered as 409. */
public class ConflictoException extends RuntimeException {

	public ConflictoException(String mensaje) {
		super(mensaje);
	}

}
