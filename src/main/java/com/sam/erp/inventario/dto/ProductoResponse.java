package com.sam.erp.inventario.dto;

import java.time.OffsetDateTime;

import com.sam.erp.inventario.Producto;

/**
 * A product as the API shows it.
 *
 * @param stockBajo true when stock is at or below the minimum (low-stock alert)
 */
public record ProductoResponse(
		Long id,
		String codigoSku,
		String nombre,
		String presentacion,
		int stockActual,
		int stockMinimo,
		boolean stockBajo,
		boolean activo,
		OffsetDateTime creadoEn,
		Long categoriaId,
		String categoria,
		int imagenVersion) {

	public static ProductoResponse from(Producto producto) {
		return new ProductoResponse(
				producto.getId(),
				producto.getCodigoSku(),
				producto.getNombre(),
				producto.getPresentacion(),
				producto.getStockActual(),
				producto.getStockMinimo(),
				producto.isStockBajo(),
				producto.isActivo(),
				producto.getCreadoEn(),
				producto.getCategoria() == null ? null : producto.getCategoria().getId(),
				producto.getCategoria() == null ? null : producto.getCategoria().getNombre(),
				producto.getImagenVersion());
	}

}
