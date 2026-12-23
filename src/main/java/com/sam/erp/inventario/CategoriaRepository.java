package com.sam.erp.inventario;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoriaRepository extends JpaRepository<Categoria, Long> {

	List<Categoria> findAllByOrderByNombre();

	boolean existsByNombreIgnoreCase(String nombre);

	boolean existsByPrefijo(String prefijo);

}
