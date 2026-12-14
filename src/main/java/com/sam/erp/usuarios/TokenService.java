package com.sam.erp.usuarios;

import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.sam.erp.config.JwtProperties;
import com.sam.erp.config.SecurityConfig;

/** Issues the signed login token (JWT) for an authenticated account. */
@Service
public class TokenService {

	/** Credentials version of the account when the token was issued (see Usuario#cambiarPassword). */
	public static final String CLAIM_VERSION_CREDENCIALES = "cv";

	private final JwtEncoder jwtEncoder;
	private final JwtProperties properties;

	public TokenService(JwtEncoder jwtEncoder, JwtProperties properties) {
		this.jwtEncoder = jwtEncoder;
		this.properties = properties;
	}

	public TokenEmitido emitir(Usuario usuario) {
		Instant ahora = Instant.now();
		Instant expira = ahora.plus(properties.expiracion());

		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(SecurityConfig.JWT_ISSUER)
				.subject(usuario.getUsername())
				.claim("uid", usuario.getId())
				.claim(SecurityConfig.CLAIM_ROL, usuario.getRol().name())
				.claim(CLAIM_VERSION_CREDENCIALES, usuario.getVersionCredenciales())
				.issuedAt(ahora)
				.expiresAt(expira)
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

		String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new TokenEmitido(token, expira);
	}

	/** A signed token and the moment it stops being valid. */
	public record TokenEmitido(String token, Instant expiraEn) {
	}

}
