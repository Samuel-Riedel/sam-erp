package com.sam.erp.usuarios.dto;

import java.time.OffsetDateTime;

import com.sam.erp.usuarios.Rol;
import com.sam.erp.usuarios.Usuario;

/** Public view of an account. Deliberately has no password hash. */
public record UsuarioResponse(
		Long id,
		String nombre,
		String username,
		Rol rol,
		boolean activo,
		OffsetDateTime creadoEn) {

	public static UsuarioResponse from(Usuario usuario) {
		return new UsuarioResponse(
				usuario.getId(),
				usuario.getNombre(),
				usuario.getUsername(),
				usuario.getRol(),
				usuario.isActivo(),
				usuario.getCreadoEn());
	}

}
