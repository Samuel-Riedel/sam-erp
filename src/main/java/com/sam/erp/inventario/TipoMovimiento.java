package com.sam.erp.inventario;

/** Direction of a stock movement. Stored as text in movimientos_inventario.tipo_movimiento. */
public enum TipoMovimiento {

	/** Stock comes in (purchase, return, correction upwards). */
	ENTRADA,

	/** Stock goes out (sale to a customer, loss, correction downwards). */
	SALIDA

}
