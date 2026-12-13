package com.sam.erp.config;

import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.sam.erp.usuarios.Rol;
import com.sam.erp.usuarios.UsuarioJwtAuthenticationConverter;

/**
 * Stateless security: the client logs in once at POST /api/auth/login, gets a
 * signed token (JWT) and sends it on every request as "Authorization: Bearer ...".
 * No server session and no cookies, so CSRF protection is not needed.
 *
 * <h2>Roles (business rule 6)</h2>
 * SUPER_USER includes everything ADMIN can do, and ADMIN includes everything
 * USER can do (see {@link #roleHierarchy()}). Access is checked at two levels:
 * <ul>
 * <li><b>By URL</b>, below: the PWA files are public, /api/sistema/** needs SUPER_USER, /api/usuarios/**
 * needs ADMIN, any other /api/** needs USER (so every logged-in role).</li>
 * <li><b>By method</b>, for single actions inside a shared area, for example an
 * authorized stock adjustment: {@code @PreAuthorize("hasRole('ADMIN')")}.</li>
 * </ul>
 * Missing or invalid token: 401. Valid token but not enough role: 403.
 */
@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

	/** Issuer written into, and required in, every token. */
	public static final String JWT_ISSUER = "sam-erp";

	/** Token claim with the role at login time (informative: access uses the current role in the database). */
	public static final String CLAIM_ROL = "rol";

	/**
	 * Static files of the PWA in src/main/resources/static, served without a token. The manifest and the
	 * service worker must be public too: the browser fetches them without the app's token.
	 */
	static final String[] ARCHIVOS_PUBLICOS = { "/", "/index.html", "/manifest.json", "/sw.js", "/css/**", "/js/**",
			"/img/**", "/favicon.ico" };

	/** Everything (scripts, styles, API calls) only from this same server; no framing. */
	static final String CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'self'; style-src 'self'; "
			+ "img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'self'; "
			+ "form-action 'self'; frame-ancestors 'none'";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, ProblemDetailSecurityHandler problemHandler,
			UsuarioJwtAuthenticationConverter usuarioJwtConverter) throws Exception {
		http
				.csrf(csrf -> csrf.disable())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				// The PWA only runs our own files: no inline or third-party scripts, so an
				// injected <script> cannot run even if some text slipped through as HTML.
				.headers(h -> h.contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY)))
				.authorizeHttpRequests(auth -> auth
						// The app's own files (login screen, CSS, JS, icons) hold no data: public.
						.requestMatchers(ARCHIVOS_PUBLICOS).permitAll()
						.requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
						.requestMatchers("/error").permitAll()
						.requestMatchers("/api/sistema/**").hasRole(Rol.SUPER_USER.name())
						.requestMatchers("/api/usuarios/**").hasRole(Rol.ADMIN.name())
						.requestMatchers("/api/**").hasRole(Rol.USER.name())
						.anyRequest().authenticated())
				.oauth2ResourceServer(rs -> rs
						// every request re-checks the account in the database (active? current role?)
						.jwt(jwt -> jwt.jwtAuthenticationConverter(usuarioJwtConverter))
						.authenticationEntryPoint(problemHandler)
						.accessDeniedHandler(problemHandler))
				.exceptionHandling(e -> e
						.authenticationEntryPoint(problemHandler)
						.accessDeniedHandler(problemHandler));
		return http.build();
	}

	/** SUPER_USER &gt; ADMIN &gt; USER. Used by URL rules and by @PreAuthorize. */
	@Bean
	static RoleHierarchy roleHierarchy() {
		return RoleHierarchyImpl.withDefaultRolePrefix()
				.role(Rol.SUPER_USER.name()).implies(Rol.ADMIN.name())
				.role(Rol.ADMIN.name()).implies(Rol.USER.name())
				.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
			PasswordEncoder passwordEncoder) {
		DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
		provider.setPasswordEncoder(passwordEncoder);
		return new ProviderManager(provider);
	}

	@Bean
	JwtEncoder jwtEncoder(JwtProperties properties) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(signingKey(properties)));
	}

	@Bean
	JwtDecoder jwtDecoder(JwtProperties properties) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(signingKey(properties))
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
		// Checks signature, expiry and that we issued the token.
		decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(JWT_ISSUER));
		return decoder;
	}

	private static SecretKey signingKey(JwtProperties properties) {
		if (properties.secret() == null || properties.secret().isBlank()) {
			throw new IllegalStateException("sam.jwt.secret is not set: define JWT_SECRET in .env or the environment");
		}
		byte[] key = Base64.getDecoder().decode(properties.secret());
		if (key.length < 32) {
			throw new IllegalStateException("JWT_SECRET must be at least 32 bytes (256 bits) once Base64-decoded");
		}
		return new SecretKeySpec(key, "HmacSHA256");
	}

}
