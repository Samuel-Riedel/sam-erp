package com.sam.erp.inventario;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * A product in the catalogue and its current stock.
 *
 * <p>{@code stockActual} has no public setter on purpose: stock only changes
 * through a stock movement that also writes the kardex, inside one transaction
 * (business rules 2 and 3), via {@link InventarioService#registrarMovimiento}.
 */
@Entity
@Table(name = "productos")
public class Producto {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** Assigned by a database trigger (CAS-0001, or PROD-0001 without category); read back after saving. */
	@Generated(event = { EventType.INSERT, EventType.UPDATE })
	@Column(name = "codigo_sku", insertable = false, updatable = false, length = 20)
	private String codigoSku;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "categoria_id")
	private Categoria categoria;

	/** 0 = no photo. Changed only by {@link ImagenProductoController}. */
	@Column(name = "imagen_version", insertable = false, updatable = false)
	private int imagenVersion;

	@Column(nullable = false, length = 150)
	private String nombre;

	@Column(length = 100)
	private String presentacion;

	@Column(name = "stock_actual", nullable = false)
	private int stockActual;

	@Column(name = "stock_minimo", nullable = false)
	private int stockMinimo;

	@Column(nullable = false)
	private boolean activo = true;

	/** Set by the database (DEFAULT now()). */
	@Generated
	@Column(name = "creado_en", nullable = false, insertable = false, updatable = false)
	private OffsetDateTime creadoEn;

	protected Producto() {
		// for JPA
	}

	/** New products always start with zero stock; stock enters through an ENTRADA movement. */
	public Producto(String nombre, String presentacion, int stockMinimo) {
		this.nombre = nombre;
		this.presentacion = presentacion;
		this.stockMinimo = stockMinimo;
		this.stockActual = 0;
	}

	/**
	 * Adds stock. Only {@link InventarioService} calls this, inside the same
	 * transaction that writes the ENTRADA to the kardex.
	 */
	void sumarStock(int cantidad) {
		this.stockActual = Math.addExact(this.stockActual, cantidad);
	}

	/**
	 * Takes stock out (business rule 2). Only {@link InventarioService} calls this,
	 * with the row locked, inside the same transaction that writes the SALIDA.
	 *
	 * @throws InsufficientStockException if there is less stock than requested
	 */
	void restarStock(int cantidad) {
		if (cantidad > this.stockActual) {
			throw new InsufficientStockException(codigoSku, this.stockActual, cantidad);
		}
		this.stockActual -= cantidad;
	}

	/** True when stock is at or below the minimum (low-stock alert). */
	public boolean isStockBajo() {
		return stockActual <= stockMinimo;
	}

	public Long getId() {
		return id;
	}

	public String getCodigoSku() {
		return codigoSku;
	}

	public Categoria getCategoria() {
		return categoria;
	}

	public void setCategoria(Categoria categoria) {
		this.categoria = categoria;
	}

	public int getImagenVersion() {
		return imagenVersion;
	}

	public String getNombre() {
		return nombre;
	}

	public void setNombre(String nombre) {
		this.nombre = nombre;
	}

	public String getPresentacion() {
		return presentacion;
	}

	public void setPresentacion(String presentacion) {
		this.presentacion = presentacion;
	}

	public int getStockActual() {
		return stockActual;
	}

	public int getStockMinimo() {
		return stockMinimo;
	}

	public void setStockMinimo(int stockMinimo) {
		this.stockMinimo = stockMinimo;
	}

	public boolean isActivo() {
		return activo;
	}

	public void setActivo(boolean activo) {
		this.activo = activo;
	}

	public OffsetDateTime getCreadoEn() {
		return creadoEn;
	}

}
