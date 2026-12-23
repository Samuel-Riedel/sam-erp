package com.sam.erp.inventario;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sam.erp.config.ConflictoException;
import com.sam.erp.inventario.dto.CategoriaResponse;
import com.sam.erp.inventario.dto.CrearCategoriaRequest;

@Service
public class CategoriaService {

	private final CategoriaRepository repository;

	public CategoriaService(CategoriaRepository repository) {
		this.repository = repository;
	}

	@Transactional(readOnly = true)
	public List<CategoriaResponse> listar() {
		return repository.findAllByOrderByNombre().stream().map(CategoriaResponse::from).toList();
	}

	@Transactional
	public CategoriaResponse crear(CrearCategoriaRequest request) {
		String nombre = request.nombre().strip();
		String prefijo = request.prefijo().toUpperCase(Locale.ROOT);
		if (repository.existsByNombreIgnoreCase(nombre)) {
			throw new ConflictoException("Ya existe la categoría " + nombre + ".");
		}
		if (repository.existsByPrefijo(prefijo)) {
			throw new ConflictoException("Las letras " + prefijo + " ya las usa otra categoría.");
		}
		return CategoriaResponse.from(repository.saveAndFlush(new Categoria(nombre, prefijo)));
	}

}
