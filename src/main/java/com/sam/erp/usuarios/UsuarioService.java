package com.sam.erp.usuarios;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sam.erp.config.AccionNoPermitidaException;
import com.sam.erp.config.ConflictoException;
import com.sam.erp.config.RecursoNoEncontradoException;
import com.sam.erp.config.SolicitudInvalidaException;
import com.sam.erp.usuarios.dto.CrearUsuarioRequest;
import com.sam.erp.usuarios.dto.UsuarioResponse;

/**
 * Account management (business rule 6). Only ADMIN and SUPER_USER reach it
 * (URL rule on /api/usuarios/**). On top of that:
 * <ul>
 * <li>an ADMIN creates and (de)activates USER accounts only;</li>
 * <li>a SUPER_USER manages any account;</li>
 * <li>nobody can deactivate their own account, so the business can never lock
 * itself out by mistake;</li>
 * <li>anyone changes their own password (knowing the current one); resetting
 * someone else's follows the same role rules as creating accounts.</li>
 * <li>the optional login email: anyone here can change their own, and someone
 * else's with the same role rules as creating accounts.</li>
 * </ul>
 * Changing or resetting a password closes every session opened before it.
 */
@Service
public class UsuarioService {

	private final UsuarioRepository usuarioRepository;
	private final PasswordEncoder passwordEncoder;

	public UsuarioService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder) {
		this.usuarioRepository = usuarioRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional(readOnly = true)
	public List<UsuarioResponse> listar() {
		return usuarioRepository.findAllByOrderByNombreAsc().stream()
				.map(UsuarioResponse::from)
				.toList();
	}

	@Transactional
	public UsuarioResponse crear(CrearUsuarioRequest request, String usernameActor) {
		Usuario actor = cargarActor(usernameActor);
		exigirPuedeGestionar(actor, request.rol(), "crear");

		if (usuarioRepository.existsByUsername(request.username())) {
			throw new ConflictoException("Ya existe un usuario con el nombre de usuario '" + request.username() + "'.");
		}
		if (request.email() != null && usuarioRepository.existsByEmail(request.email())) {
			throw emailEnUso(request.email());
		}
		Usuario nuevo = new Usuario(request.nombre().strip(), request.username(),
				passwordEncoder.encode(request.password()), request.rol());
		nuevo.setEmail(request.email());
		try {
			// flush now, so a duplicate created at the same moment by someone else
			// fails here (unique constraint) and becomes a clean 409
			nuevo = usuarioRepository.saveAndFlush(nuevo);
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictoException("Ya existe una cuenta con ese nombre de usuario o ese email.");
		}
		return UsuarioResponse.from(nuevo);
	}

	/**
	 * Sets, changes or removes ({@code null}) the email an account logs in with.
	 * Anyone who reaches this can change their own; someone else's follows the
	 * same role rules as creating accounts. Not a credential: sessions stay open.
	 */
	@Transactional
	public UsuarioResponse cambiarEmail(Long id, String email, String usernameActor) {
		Usuario actor = cargarActor(usernameActor);
		Usuario objetivo = usuarioRepository.findById(id)
				.orElseThrow(() -> new RecursoNoEncontradoException("No existe el usuario con id " + id + "."));
		if (!objetivo.getId().equals(actor.getId())) {
			exigirPuedeGestionar(actor, objetivo.getRol(), "cambiar el email de");
		}
		if (email != null && usuarioRepository.existsByEmailAndIdNot(email, objetivo.getId())) {
			throw emailEnUso(email);
		}
		objetivo.setEmail(email);
		try {
			usuarioRepository.flush();   // same reason as in crear(): a clean 409 if someone was faster
		}
		catch (DataIntegrityViolationException ex) {
			throw emailEnUso(email);
		}
		return UsuarioResponse.from(objetivo);
	}

	@Transactional
	public UsuarioResponse cambiarEstado(Long id, boolean activo, String usernameActor) {
		Usuario actor = cargarActor(usernameActor);
		Usuario objetivo = usuarioRepository.findById(id)
				.orElseThrow(() -> new RecursoNoEncontradoException("No existe el usuario con id " + id + "."));

		if (objetivo.getId().equals(actor.getId())) {
			throw new AccionNoPermitidaException("No puedes cambiar el estado de tu propia cuenta.");
		}
		exigirPuedeGestionar(actor, objetivo.getRol(), activo ? "activar" : "desactivar");

		objetivo.setActivo(activo);
		return UsuarioResponse.from(objetivo);
	}

	/**
	 * The logged-in user changes their own password. Returns the account so the
	 * caller can issue a fresh token: the old ones stop working.
	 */
	@Transactional
	public Usuario cambiarPasswordPropia(String username, String passwordActual, String passwordNueva) {
		Usuario usuario = cargarActor(username);
		if (!passwordEncoder.matches(passwordActual, usuario.getPasswordHash())) {
			throw new SolicitudInvalidaException("La contraseña actual no es correcta.");
		}
		if (passwordEncoder.matches(passwordNueva, usuario.getPasswordHash())) {
			throw new SolicitudInvalidaException("La contraseña nueva debe ser distinta de la actual.");
		}
		usuario.cambiarPassword(passwordEncoder.encode(passwordNueva));
		return usuario;
	}

	/** An ADMIN or SUPER_USER sets a new password for another account; its sessions close at once. */
	@Transactional
	public UsuarioResponse restablecerPassword(Long id, String passwordNueva, String usernameActor) {
		Usuario actor = cargarActor(usernameActor);
		Usuario objetivo = usuarioRepository.findById(id)
				.orElseThrow(() -> new RecursoNoEncontradoException("No existe el usuario con id " + id + "."));
		if (objetivo.getId().equals(actor.getId())) {
			throw new AccionNoPermitidaException(
					"Para tu propia cuenta usa \"Cambiar contraseña\" (pide la contraseña actual).");
		}
		exigirPuedeGestionar(actor, objetivo.getRol(), "restablecer la contraseña de");
		objetivo.cambiarPassword(passwordEncoder.encode(passwordNueva));
		return UsuarioResponse.from(objetivo);
	}

	private void exigirPuedeGestionar(Usuario actor, Rol rolObjetivo, String accion) {
		boolean permitido = switch (actor.getRol()) {
			case SUPER_USER -> true;
			case ADMIN -> rolObjetivo == Rol.USER;
			case USER -> false;
		};
		if (!permitido) {
			throw new AccionNoPermitidaException(
					"Tu rol (" + actor.getRol() + ") no puede " + accion + " cuentas " + rolObjetivo + ".");
		}
	}

	private static ConflictoException emailEnUso(String email) {
		return new ConflictoException("Ya existe una cuenta con el email '" + email + "'.");
	}

	private Usuario cargarActor(String username) {
		return usuarioRepository.findByUsername(username)
				.orElseThrow(() -> new AccionNoPermitidaException("Tu cuenta ya no existe."));
	}

}
