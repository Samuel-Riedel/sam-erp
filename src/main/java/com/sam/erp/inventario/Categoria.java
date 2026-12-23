package com.sam.erp.inventario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A product category. Its three letters start the codes of its products (CAS-0001). */
@Entity
@Table(name = "categorias")
public class Categoria {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 60)
	private String nombre;

	@Column(nullable = false, updatable = false, length = 3)
	private String prefijo;

	protected Categoria() {
		// for JPA
	}

	public Categoria(String nombre, String prefijo) {
		this.nombre = nombre;
		this.prefijo = prefijo;
	}

	public Long getId() {
		return id;
	}

	public String getNombre() {
		return nombre;
	}

	public String getPrefijo() {
		return prefijo;
	}

}
