package com.sam.erp.inventario;

import com.sam.erp.config.SolicitudInvalidaException;

/** A SALIDA asked for more units than are in stock (business rule 2). Answered as 400. */
public class InsufficientStockException extends SolicitudInvalidaException {

	public InsufficientStockException(String codigoSku, int disponible, int solicitado) {
		super("Stock insuficiente para " + codigoSku + ": hay " + disponible + " y se pidieron " + solicitado + ".");
	}

}
