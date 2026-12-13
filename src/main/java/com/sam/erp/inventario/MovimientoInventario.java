package com.sam.erp.inventario;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.Generated;

import com.sam.erp.clientes.Cliente;
import com.sam.erp.usuarios.Usuario;

/**
 * One line of the kardex: an immutable record of a stock movement (business
 * rule 3). Every column is {@code updatable = false} except
 * {@code alertaRecompraAtendida}; the database trigger trg_movimientos_inmutables
 * enforces the same rule and also forbids DELETE. Mistakes are corrected with a
 * new, compensating movement.
 */
@Entity
@Table(name = "movimientos_inventario")
public class MovimientoInventario {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "producto_id", nullable = false, updatable = false)
	private Producto producto;

	/** Customer for a sale, if any (null for stock entries and counter sales). */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "cliente_id", updatable = false)
	private Cliente cliente;

	/** Who recorded the movement (taken from the logged-in user, never from the request). */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "usuario_id", nullable = false, updatable = false)
	private Usuario usuario;

	@Enumerated(EnumType.STRING)
	@Column(name = "tipo_movimiento", nullable = false, updatable = false, length = 10)
	private TipoMovimiento tipoMovimiento;

	@Column(nullable = false, updatable = false)
	private int cantidad;

	@Column(updatable = false)
	private String motivo;

	/** Honduras date when the customer is expected to buy again (sales to a customer only). */
	@Column(name = "fecha_proxima_recompra", updatable = false)
	private LocalDate fechaProximaRecompra;

	/** The only column that may change: true once the reminder has been dealt with. */
	@Column(name = "alerta_recompra_atendida", nullable = false)
	private boolean alertaRecompraAtendida;

	/** Set by the database (DEFAULT now()). */
	@Generated
	@Column(name = "fecha_movimiento", nullable = false, insertable = false, updatable = false)
	private OffsetDateTime fechaMovimiento;

	protected MovimientoInventario() {
		// for JPA
	}

	public MovimientoInventario(Producto producto, Cliente cliente, Usuario usuario, TipoMovimiento tipoMovimiento,
			int cantidad, String motivo, LocalDate fechaProximaRecompra) {
		this.producto = producto;
		this.cliente = cliente;
		this.usuario = usuario;
		this.tipoMovimiento = tipoMovimiento;
		this.cantidad = cantidad;
		this.motivo = motivo;
		this.fechaProximaRecompra = fechaProximaRecompra;
		this.alertaRecompraAtendida = false;
	}

	/** Closes the repurchase reminder ("Marcar como contactado", or a newer sale replaced it). */
	public void marcarAlertaAtendida() {
		this.alertaRecompraAtendida = true;
	}

	public Long getId() {
		return id;
	}

	public Producto getProducto() {
		return producto;
	}

	public Cliente getCliente() {
		return cliente;
	}

	/** The customer's id without loading the customer row; null when there is no customer. */
	public Long getClienteId() {
		return cliente == null ? null : cliente.getId();
	}

	public Usuario getUsuario() {
		return usuario;
	}

	public TipoMovimiento getTipoMovimiento() {
		return tipoMovimiento;
	}

	public int getCantidad() {
		return cantidad;
	}

	public String getMotivo() {
		return motivo;
	}

	public LocalDate getFechaProximaRecompra() {
		return fechaProximaRecompra;
	}

	public boolean isAlertaRecompraAtendida() {
		return alertaRecompraAtendida;
	}

	public OffsetDateTime getFechaMovimiento() {
		return fechaMovimiento;
	}

}
