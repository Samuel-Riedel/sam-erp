package com.sam.erp.inventario.dto;

import com.sam.erp.inventario.Categoria;

public record CategoriaResponse(Long id, String nombre, String prefijo) {

	public static CategoriaResponse from(Categoria categoria) {
		return new CategoriaResponse(categoria.getId(), categoria.getNombre(), categoria.getPrefijo());
	}

}
