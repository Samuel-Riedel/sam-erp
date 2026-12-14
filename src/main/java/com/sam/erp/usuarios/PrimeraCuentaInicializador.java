package com.sam.erp.usuarios;

import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the first SUPER_USER of a new installation, so production can be logged into
 * at all: accounts are only created by an ADMIN or SUPER_USER, and the test accounts of
 * db/seed-dev never reach production.
 *
 * <p>Runs once at startup, after Flyway. It only acts when the {@code usuarios} table is
 * <b>empty</b>: as soon as any account exists it never creates anything again, whatever
 * the environment says. Bad or incomplete values stop the startup with a clear message
 * instead of creating a weak or half-configured administrator.
 */
@Component
@EnableConfigurationProperties(PrimeraCuentaProperties.class)
public class PrimeraCuentaInicializador implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(PrimeraCuentaInicializador.class);

	/** Same rule as accounts created through the API ({@code CrearUsuarioRequest}). */
	private static final Pattern USERNAME = Pattern.compile("^[a-z0-9._-]{3,50}$");

	/** Stricter than ordinary accounts: this one controls everything. 72 is BCrypt's limit. */
	static final int PASSWORD_MINIMO = 12;
	static final int PASSWORD_MAXIMO = 72;

	enum Resultado { CREADA, YA_HAY_CUENTAS, SIN_DATOS }

	private final UsuarioRepository usuarioRepository;
	private final PasswordEncoder passwordEncoder;
	private final PrimeraCuentaProperties properties;

	public PrimeraCuentaInicializador(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
			PrimeraCuentaProperties properties) {
		this.usuarioRepository = usuarioRepository;
		this.passwordEncoder = passwordEncoder;
		this.properties = properties;
	}

	@Override
	public void run(ApplicationArguments args) {
		crearSiNoHayCuentas(properties);
	}

	Resultado crearSiNoHayCuentas(PrimeraCuentaProperties datos) {
		if (usuarioRepository.count() > 0) {
			if (datos.password() != null && !datos.password().isBlank()) {
				log.warn("Ya existen cuentas: SAM_PRIMERA_CUENTA_* se ignora. Quite esas variables de .env.prod.");
			}
			return Resultado.YA_HAY_CUENTAS;
		}
		if (datos.vacia()) {
			log.warn("No hay ninguna cuenta y nadie podrá entrar. Defina SAM_PRIMERA_CUENTA_USERNAME, "
					+ "SAM_PRIMERA_CUENTA_NOMBRE y SAM_PRIMERA_CUENTA_PASSWORD y reinicie la app.");
			return Resultado.SIN_DATOS;
		}

		validar(datos);
		usuarioRepository.saveAndFlush(new Usuario(datos.nombre().strip(), datos.username(),
				passwordEncoder.encode(datos.password()), Rol.SUPER_USER));
		log.info("Creada la primera cuenta SUPER_USER '{}'. Quite SAM_PRIMERA_CUENTA_PASSWORD de .env.prod.",
				datos.username());
		return Resultado.CREADA;
	}

	private static void validar(PrimeraCuentaProperties datos) {
		if (datos.username() == null || !USERNAME.matcher(datos.username()).matches()) {
			throw new IllegalStateException("SAM_PRIMERA_CUENTA_USERNAME debe tener 3 a 50 caracteres: "
					+ "minúsculas, números, punto, guion o guion bajo.");
		}
		if (datos.nombre() == null || datos.nombre().isBlank() || datos.nombre().strip().length() > 100) {
			throw new IllegalStateException("SAM_PRIMERA_CUENTA_NOMBRE es obligatorio (máximo 100 caracteres).");
		}
		String password = datos.password();
		if (password == null || password.length() < PASSWORD_MINIMO || password.length() > PASSWORD_MAXIMO) {
			throw new IllegalStateException("SAM_PRIMERA_CUENTA_PASSWORD debe tener entre " + PASSWORD_MINIMO
					+ " y " + PASSWORD_MAXIMO + " caracteres.");
		}
	}

}
