package com.sam.erp.usuarios;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Runs on every request that carries a valid token. Looks the account up in the
 * database, so that:
 * <ul>
 * <li>a deactivated (or deleted) account is rejected at once with 401, not
 * hours later when its token expires;</li>
 * <li>the role used is the current one in the database, not the one written
 * into the token at login.</li>
 * </ul>
 */
@Component
public class UsuarioJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

	private final UsuarioRepository usuarioRepository;

	public UsuarioJwtAuthenticationConverter(UsuarioRepository usuarioRepository) {
		this.usuarioRepository = usuarioRepository;
	}

	@Override
	public AbstractAuthenticationToken convert(Jwt jwt) {
		Usuario usuario = usuarioRepository.findByUsername(jwt.getSubject())
				.filter(Usuario::isActivo)
				.orElseThrow(() -> new DisabledException("Account missing or inactive"));

		return new JwtAuthenticationToken(jwt,
				List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getRol().name())),
				usuario.getUsername());
	}

}
