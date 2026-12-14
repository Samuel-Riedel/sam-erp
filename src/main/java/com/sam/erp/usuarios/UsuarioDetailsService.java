package com.sam.erp.usuarios;

import java.util.Optional;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads accounts from the usuarios table for the login check. People log in
 * with their username or their email: usernames never contain "@", so text
 * with "@" is looked up as an email and anything else as a username.
 * <p>
 * The account found is always returned under its username, so the token and
 * the rest of the app keep working with usernames only. An unknown email gets
 * the same answer (and the same timing, see Spring's DaoAuthenticationProvider)
 * as an unknown username, so nobody can find out which emails have an account.
 */
@Service
public class UsuarioDetailsService implements UserDetailsService {

	private final UsuarioRepository usuarioRepository;

	public UsuarioDetailsService(UsuarioRepository usuarioRepository) {
		this.usuarioRepository = usuarioRepository;
	}

	/** @param usuarioOEmail already trimmed and lowercased (see {@link com.sam.erp.usuarios.dto.LoginRequest}) */
	@Override
	@Transactional(readOnly = true)
	public UserDetails loadUserByUsername(String usuarioOEmail) {
		Optional<Usuario> cuenta = EmailUsuario.pareceEmail(usuarioOEmail)
				? usuarioRepository.findByEmail(usuarioOEmail)
				: usuarioRepository.findByUsername(usuarioOEmail);
		Usuario usuario = cuenta.orElseThrow(() -> new UsernameNotFoundException("Unknown user"));

		return User.withUsername(usuario.getUsername())
				.password(usuario.getPasswordHash())
				.roles(usuario.getRol().name())
				.disabled(!usuario.isActivo())
				.build();
	}

}
