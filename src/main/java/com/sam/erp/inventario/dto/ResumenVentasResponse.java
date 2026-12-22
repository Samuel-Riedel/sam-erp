package com.sam.erp.inventario.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Sales of a period (both days included, Honduras time). One sale is everything
 * sold in one go, however many products it has.
 *
 * @param totalVentas      all sales, with or without a customer
 * @param ventasSinCliente sales recorded without choosing a customer
 * @param clientes         who bought, most sales first
 */
public record ResumenVentasResponse(LocalDate desde, LocalDate hasta, long totalVentas, long ventasSinCliente,
		List<ClienteVentas> clientes) {

	public record ClienteVentas(Long clienteId, String codigoCliente, String cliente, long ventas) {
	}

}
