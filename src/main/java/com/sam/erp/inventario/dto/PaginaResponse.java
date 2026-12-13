package com.sam.erp.inventario.dto;

import java.util.List;

/**
 * A page of results.
 *
 * @param pagina          page number, starting at 0
 * @param tamano          page size requested
 * @param totalElementos  total rows across all pages
 * @param totalPaginas    number of pages
 */
public record PaginaResponse<T>(List<T> contenido, int pagina, int tamano, long totalElementos, int totalPaginas) {

	public static <T> PaginaResponse<T> of(List<T> contenido, int pagina, int tamano, long totalElementos) {
		int totalPaginas = (int) ((totalElementos + tamano - 1) / tamano);
		return new PaginaResponse<>(contenido, pagina, tamano, totalElementos, totalPaginas);
	}

}
