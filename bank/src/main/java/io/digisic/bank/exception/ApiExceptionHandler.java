package io.digisic.bank.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;

import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import io.digisic.bank.service.P2PPaymentService;
import io.digisic.bank.service.StatementService;

/*
 * JSON error bodies {"status","error","message"} for the REST API (@RestController beans only;
 * web pages keep their own error handling). Business-rule failures from the services
 * (IllegalArgumentException) are 400 and state conflicts (IllegalStateException) are 409.
 */
@RestControllerAdvice(annotations = RestController.class)
public class ApiExceptionHandler {

	@ExceptionHandler({ RestBadRequestException.class, RestForbiddenException.class, RestObjectNotFoundException.class,
			RestNotAcceptableException.class, RestInvalidArguementException.class, RestServiceUnavailableException.class })
	public ResponseEntity<Map<String, Object>> restException(RuntimeException ex) {
		ResponseStatus rs = AnnotationUtils.findAnnotation(ex.getClass(), ResponseStatus.class);
		HttpStatus status = rs == null ? HttpStatus.INTERNAL_SERVER_ERROR : (rs.code() != HttpStatus.INTERNAL_SERVER_ERROR ? rs.code() : rs.value());
		return body(status, ex.getMessage());
	}

	@ExceptionHandler({ IllegalArgumentException.class, P2PPaymentService.P2PValidationException.class,
			StatementService.StatementException.class })
	public ResponseEntity<Map<String, Object>> badRequest(RuntimeException ex) {
		return body(HttpStatus.BAD_REQUEST, ex.getMessage());
	}

	/* @PreAuthorize failures (e.g. admin-only endpoints called by a customer). */
	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<Map<String, Object>> forbidden(AccessDeniedException ex) {
		return body(HttpStatus.FORBIDDEN, "Access denied.");
	}

	@ExceptionHandler(IllegalStateException.class)
	public ResponseEntity<Map<String, Object>> conflict(IllegalStateException ex) {
		return body(HttpStatus.CONFLICT, ex.getMessage());
	}

	/* @Validated request parameters, e.g. action=CREDIT|DEBIT on account transactions. */
	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<Map<String, Object>> invalidParameter(ConstraintViolationException ex) {
		String message = ex.getConstraintViolations().stream().map(ConstraintViolation::getMessage)
				.sorted().reduce((a, b) -> a + " " + b).orElse("Invalid request parameter.");
		return body(HttpStatus.BAD_REQUEST, message);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<Map<String, Object>> unreadable(HttpMessageNotReadableException ex) {
		return body(HttpStatus.BAD_REQUEST, "Request body is missing or is not valid JSON.");
	}

	@ExceptionHandler({ MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class })
	public ResponseEntity<Map<String, Object>> badParameter(Exception ex) {
		String name = ex instanceof MethodArgumentTypeMismatchException m ? m.getName()
				: ((MissingServletRequestParameterException) ex).getParameterName();
		return body(HttpStatus.BAD_REQUEST, "Missing or invalid parameter: " + name);
	}

	static ResponseEntity<Map<String, Object>> body(HttpStatus status, String message) {
		Map<String, Object> b = new LinkedHashMap<>();
		b.put("status", status.value());
		b.put("error", status.getReasonPhrase());
		b.put("message", message == null || message.isBlank() ? status.getReasonPhrase() : message);
		return ResponseEntity.status(status).body(b);
	}
}
