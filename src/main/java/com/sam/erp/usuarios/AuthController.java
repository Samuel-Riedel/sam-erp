package com.sam.erp.usuarios;

import java.time.ZoneId;

import jakarta.validation.Valid;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sam.erp.SamErpApplication;
import com.sam.erp.usuarios.dto.CambiarPasswordRequest;
import com.sam.erp.usuarios.dto.LoginRequest;
import com.sam.erp.usuarios.dto.LoginResponse;
import com.sam.erp.usuarios.dto.UsuarioResponse;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private static final ZoneId HONDURAS = ZoneId.of(SamErpApplication.ZONA_HORARIA);

	private final AuthenticationManager authenticationManager;
	private final UsuarioRepository usuarioRepository;
	private final TokenService tokenService;
	private final UsuarioService usuarioService;

	public AuthController(AuthenticationManager authenticationManager, UsuarioRepository usuarioRepository,
			TokenService tokenService, UsuarioService usuarioService) {
		this.authenticationManager = authenticationManager;
		this.usuarioRepository = usuarioRepository;
		this.tokenService = tokenService;
		this.usuarioService = usuarioService;
	}

	/**
	 * Checks username (or email) and password; returns a token. Wrong password,
	 * unknown username or email, or inactive account: the same 401.
	 */
	@PostMapping("/login")
	@Transactional(readOnly = true)
	public LoginResponse login(@Valid @RequestBody LoginRequest request) {
		Authentication autenticado = authenticationManager.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()));

		// getName() is the account's username even when the person typed their email
		Usuario usuario = usuarioRepository.findByUsername(autenticado.getName())
				.orElseThrow(() -> new BadCredentialsException("Unknown user"));
		return respuestaConToken(usuario);
	}

	/**
	 * Changes the logged-in user's own password (the current one is required).
	 * Every older session stops working, so a fresh token is returned to keep this
	 * one open. Wrong current password: 400, not 401 (which would log the user out).
	 */
	@PatchMapping("/password")
	public LoginResponse cambiarPassword(@Valid @RequestBody CambiarPasswordRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		Usuario usuario = usuarioService.cambiarPasswordPropia(jwt.getSubject(), request.passwordActual(),
				request.passwordNueva());
		return respuestaConToken(usuario);
	}

	/** The account behind the token. If it was deactivated after login: 401. */
	@GetMapping("/me")
	@Transactional(readOnly = true)
	public UsuarioResponse me(@AuthenticationPrincipal Jwt jwt) {
		return usuarioRepository.findByUsername(jwt.getSubject())
				.filter(Usuario::isActivo)
				.map(UsuarioResponse::from)
				.orElseThrow(() -> new BadCredentialsException("Account no longer active"));
	}

	private LoginResponse respuestaConToken(Usuario usuario) {
		TokenService.TokenEmitido token = tokenService.emitir(usuario);
		return new LoginResponse(token.token(), "Bearer", token.expiraEn().atZone(HONDURAS).toOffsetDateTime(),
				UsuarioResponse.from(usuario));
	}

}
