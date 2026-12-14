package com.sam.erp.usuarios;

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
 * An account that can log in. Never returned directly by the API: controllers
 * map it to {@link com.sam.erp.usuarios.dto.UsuarioResponse}, which has no
 * password hash.
 */
@Entity
@Table(name = "usuarios")
public class Usuario {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String nombre;

	@Column(nullable = false, unique = true, length = 50)
	private String username;

	/** Optional, lowercase and unique: lets the person log in with it instead of the username. */
	@Column(unique = true, length = EmailUsuario.LONGITUD_MAXIMA)
	private String email;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Rol rol;

	@Column(nullable = false)
	private boolean activo = true;

	/** Set by the database (DEFAULT now()); Hibernate reads it back right after the insert. */
	@Generated
	@Column(name = "creado_en", nullable = false, insertable = false, updatable = false)
	private OffsetDateTime creadoEn;

	/**
	 * Goes up by 1 with every password change or reset. Login tokens carry the
	 * version they were issued with; an older one is rejected (see
	 * {@link UsuarioJwtAuthenticationConverter}).
	 */
	@Column(name = "version_credenciales", nullable = false)
	private int versionCredenciales;

	protected Usuario() {
		// for JPA
	}

	public Usuario(String nombre, String username, String passwordHash, Rol rol) {
		this.nombre = nombre;
		this.username = username;
		this.passwordHash = passwordHash;
		this.rol = rol;
	}

	public Long getId() {
		return id;
	}

	public String getNombre() {
		return nombre;
	}

	public String getUsername() {
		return username;
	}

	public String getEmail() {
		return email;
	}

	/** {@code null} removes the email: the account then logs in with the username only. */
	public void setEmail(String email) {
		this.email = EmailUsuario.normalizar(email);
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public Rol getRol() {
		return rol;
	}

	public boolean isActivo() {
		return activo;
	}

	public void setActivo(boolean activo) {
		this.activo = activo;
	}

	public int getVersionCredenciales() {
		return versionCredenciales;
	}

	/** New password (already hashed): every token issued before stops working. */
	public void cambiarPassword(String nuevoHash) {
		this.passwordHash = nuevoHash;
		this.versionCredenciales++;
	}

	public OffsetDateTime getCreadoEn() {
		return creadoEn;
	}

}
