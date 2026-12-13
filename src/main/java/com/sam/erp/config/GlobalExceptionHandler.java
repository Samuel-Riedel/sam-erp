package com.sam.erp.config;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns errors into RFC 7807 "problem details" JSON. Spring's own errors
 * (validation, malformed JSON, ...) come from the parent class as 400s.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	/**
	 * Wrong password, unknown user or inactive account all get the same answer,
	 * so the response never reveals which usernames exist.
	 */
	@ExceptionHandler(AuthenticationException.class)
	ProblemDetail handleAuthentication(AuthenticationException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
				"Usuario o contraseña incorrectos, o cuenta inactiva.");
		problem.setTitle("No autorizado");
		return problem;
	}

	@ExceptionHandler(SolicitudInvalidaException.class)
	ProblemDetail handleSolicitudInvalida(SolicitudInvalidaException ex) {
		return problema(HttpStatus.BAD_REQUEST, "Solicitud no válida", ex.getMessage());
	}

	@ExceptionHandler(RecursoNoEncontradoException.class)
	ProblemDetail handleNoEncontrado(RecursoNoEncontradoException ex) {
		return problema(HttpStatus.NOT_FOUND, "No encontrado", ex.getMessage());
	}

	@ExceptionHandler(ConflictoException.class)
	ProblemDetail handleConflicto(ConflictoException ex) {
		return problema(HttpStatus.CONFLICT, "Conflicto", ex.getMessage());
	}

	@ExceptionHandler(AccionNoPermitidaException.class)
	ProblemDetail handleNoPermitida(AccionNoPermitidaException ex) {
		return problema(HttpStatus.FORBIDDEN, "Acción no permitida", ex.getMessage());
	}

	private static ProblemDetail problema(HttpStatus status, String title, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setTitle(title);
		return problem;
	}

}
