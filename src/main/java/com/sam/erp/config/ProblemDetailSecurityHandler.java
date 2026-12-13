package com.sam.erp.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Answers security rejections with the same RFC 7807 JSON the controllers use:
 * 401 when the token is missing, expired or forged; 403 when the token is valid
 * but the role is not high enough.
 */
@Component
public class ProblemDetailSecurityHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

	/** Sets 401 and the standard "WWW-Authenticate: Bearer ..." header. */
	private final BearerTokenAuthenticationEntryPoint bearerEntryPoint = new BearerTokenAuthenticationEntryPoint();

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {
		bearerEntryPoint.commence(request, response, authException);
		escribir(response, HttpStatus.UNAUTHORIZED, "No autenticado",
				"Falta el token de acceso, ha caducado o no es válido. Inicia sesión de nuevo.");
	}

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response,
			AccessDeniedException accessDeniedException) throws IOException {
		escribir(response, HttpStatus.FORBIDDEN, "Acceso denegado",
				"Tu rol no tiene permiso para esta acción.");
	}

	/** Only fixed texts go into the body, so nothing from the request needs escaping. */
	private static void escribir(HttpServletResponse response, HttpStatus status, String title, String detail)
			throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getWriter().write("""
				{"type":"about:blank","title":"%s","status":%d,"detail":"%s"}"""
				.formatted(title, status.value(), detail));
	}

}
