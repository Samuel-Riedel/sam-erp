package com.sam.erp.clientes;

/** Kind of customer; matches CHECK ck_clientes_tipo_cliente in the database. */
public enum TipoCliente {

	/** Buys in bulk to resell (pulperías, shops, hotels). */
	MAYORISTA,

	/** Buys for their own use. */
	DETALLE

}
