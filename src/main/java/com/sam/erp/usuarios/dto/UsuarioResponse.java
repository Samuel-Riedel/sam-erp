package com.sam.erp.usuarios.dto;

import java.time.OffsetDateTime;

import com.sam.erp.usuarios.Rol;
import com.sam.erp.usuarios.Usuario;

/**
 * Public view of an account. Deliberately has no password hash.
 * {@code email} is {@code null} when the account has none.
 */
public record UsuarioResponse(
		Long id,
		String nombre,
		String username,
		String email,
		Rol rol,
		boolean activo,
		OffsetDateTime creadoEn) {

	public static UsuarioResponse from(Usuario usuario) {
		return new UsuarioResponse(
				usuario.getId(),
				usuario.getNombre(),
				usuario.getUsername(),
				usuario.getEmail(),
				usuario.getRol(),
				usuario.isActivo(),
				usuario.getCreadoEn());
	}

}
