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

}
