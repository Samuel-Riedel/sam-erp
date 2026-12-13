package com.sam.erp.clientes;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Generated;

/**
 * A customer and how often they usually buy again (business rule 4).
 *
 * <p>Customers are never deleted, because the kardex points to them
 * (ON DELETE RESTRICT); a customer who stops buying is deactivated instead.
 */
@Entity
@Table(name = "clientes")
public class Cliente {

	/** Repurchase cycle used when none is given (business rule 4). */
	public static final int FRECUENCIA_RECOMPRA_POR_DEFECTO = 30;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** CLI-0001, CLI-0002, ... computed by the database from the id; read back after insert. */
	@Generated
	@Column(name = "codigo_cliente", insertable = false, updatable = false, length = 20)
	private String codigoCliente;

	@Column(nullable = false, length = 150)
	private String nombre;

	@Column(length = 30)
	private String telefono;

	@Enumerated(EnumType.STRING)
	@Column(name = "tipo_cliente", nullable = false, length = 20)
	private TipoCliente tipoCliente;

	/** Days between purchases; the next repurchase date is the sale's Honduras date plus this. */
	@Column(name = "frecuencia_recompra_dias", nullable = false)
	private int frecuenciaRecompraDias;

	@Column(length = 255)
	private String direccion;

	@Column(columnDefinition = "text")
	private String notas;

	@Column(nullable = false)
	private boolean activo = true;

	/** Set by the database (DEFAULT now()). */
	@Generated
	@Column(name = "creado_en", nullable = false, insertable = false, updatable = false)
	private OffsetDateTime creadoEn;

	protected Cliente() {
		// for JPA
	}

	/**
	 * @param frecuenciaRecompraDias null means the default of 30 days
	 */
	public Cliente(String nombre, String telefono, TipoCliente tipoCliente, Integer frecuenciaRecompraDias,
			String direccion, String notas) {
		this.nombre = nombre;
		this.telefono = telefono;
		this.tipoCliente = tipoCliente;
		setFrecuenciaRecompraDias(frecuenciaRecompraDias);
		this.direccion = direccion;
		this.notas = notas;
	}

	public Long getId() {
		return id;
	}

	public String getCodigoCliente() {
		return codigoCliente;
	}

	public String getNombre() {
		return nombre;
	}

	public void setNombre(String nombre) {
		this.nombre = nombre;
	}

	public String getTelefono() {
		return telefono;
	}

	public void setTelefono(String telefono) {
		this.telefono = telefono;
	}

	public TipoCliente getTipoCliente() {
		return tipoCliente;
	}

	public void setTipoCliente(TipoCliente tipoCliente) {
		this.tipoCliente = tipoCliente;
	}

	public int getFrecuenciaRecompraDias() {
		return frecuenciaRecompraDias;
	}

	/**
	 * Changing the cycle only affects future sales: reminders already in the
	 * kardex keep the date they were given.
	 *
	 * @param dias null means the default of 30 days
	 */
	public void setFrecuenciaRecompraDias(Integer dias) {
		this.frecuenciaRecompraDias = dias == null ? FRECUENCIA_RECOMPRA_POR_DEFECTO : dias;
	}

	public String getDireccion() {
		return direccion;
	}

	public void setDireccion(String direccion) {
		this.direccion = direccion;
	}

	public String getNotas() {
		return notas;
	}

	public void setNotas(String notas) {
		this.notas = notas;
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
