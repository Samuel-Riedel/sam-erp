package com.sam.erp.usuarios;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sam.erp.usuarios.dto.CambiarEmailRequest;
import com.sam.erp.usuarios.dto.CambiarEstadoRequest;
import com.sam.erp.usuarios.dto.CrearUsuarioRequest;
import com.sam.erp.usuarios.dto.RestablecerPasswordRequest;
import com.sam.erp.usuarios.dto.UsuarioResponse;

/** Account management. Only ADMIN and SUPER_USER reach /api/usuarios/** (see SecurityConfig). */
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

	private final UsuarioService usuarioService;

	public UsuarioController(UsuarioService usuarioService) {
		this.usuarioService = usuarioService;
	}

	/** All accounts, sorted by name. */
	@GetMapping
	public List<UsuarioResponse> listar() {
		return usuarioService.listar();
	}

	/** Creates an account: 201 + Location. Username or email already taken: 409. */
	@PostMapping
	public ResponseEntity<UsuarioResponse> crear(@Valid @RequestBody CrearUsuarioRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		UsuarioResponse creado = usuarioService.crear(request, jwt.getSubject());
		return ResponseEntity.created(URI.create("/api/usuarios/" + creado.id())).body(creado);
	}

	/** Sets a new password for another account (forgotten password, lost phone). Its sessions close at once. */
	@PatchMapping("/{id}/password")
	public UsuarioResponse restablecerPassword(@PathVariable Long id,
			@Valid @RequestBody RestablecerPasswordRequest request, @AuthenticationPrincipal Jwt jwt) {
		return usuarioService.restablecerPassword(id, request.passwordNueva(), jwt.getSubject());
	}

	/** Sets, changes or removes ({"email": ""}) the email the account can log in with. Taken: 409. */
	@PatchMapping("/{id}/email")
	public UsuarioResponse cambiarEmail(@PathVariable Long id, @Valid @RequestBody CambiarEmailRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		return usuarioService.cambiarEmail(id, request.email(), jwt.getSubject());
	}

	/** Activates or deactivates an account. A deactivated account loses access at once. */
	@PatchMapping("/{id}/estado")
	public UsuarioResponse cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambiarEstadoRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		return usuarioService.cambiarEstado(id, request.activo(), jwt.getSubject());
	}

}
