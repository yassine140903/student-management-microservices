package tn.fst.sms.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every error leaves the service as an RFC 7807 {@link ProblemDetail}: 404 not found, 409 conflict,
 * 400 invalid body (with one message per field in {@code errors}) or unknown reference, 503 when the
 * service's database cannot be reached. Shared by every service (sms-platform); enrollment-service adds
 * its 503 for an unavailable student-service or course-service in {@code DependencyUnavailableHandler}.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(NotFoundException.class)
	public ProblemDetail handleNotFound(NotFoundException exception) {
		return problem(HttpStatus.NOT_FOUND, "Not Found", exception.getMessage());
	}

	@ExceptionHandler(ConflictException.class)
	public ProblemDetail handleConflict(ConflictException exception) {
		return problem(HttpStatus.CONFLICT, "Conflict", exception.getMessage());
	}

	@ExceptionHandler(BadRequestException.class)
	public ProblemDetail handleBadRequest(BadRequestException exception) {
		return problem(HttpStatus.BAD_REQUEST, "Bad Request", exception.getMessage());
	}

	/**
	 * The database is down or unreachable (no connection from the pool, or no transaction can start): a
	 * temporary failure of a dependency, so 503 like the other ones, not 500. The service recovers on its
	 * own once the database is back (the connection pool reconnects).
	 */
	@ExceptionHandler({ DataAccessResourceFailureException.class, CannotCreateTransactionException.class })
	public ProblemDetail handleDatabaseUnavailable(RuntimeException exception) {
		log.warn("Database unavailable: {}", exception.getMessage());
		ProblemDetail problem = problem(HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable",
				"The database is temporarily unavailable. Try again in a moment.");
		problem.setProperty("dependency", "database");
		return problem;
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(
			MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status,
			WebRequest request) {
		Map<String, String> errors = new LinkedHashMap<>();
		exception.getBindingResult().getFieldErrors()
				.forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
		ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Validation failed",
				"Invalid request content: " + String.join(", ", errors.keySet()));
		problem.setProperty("errors", errors);
		return ResponseEntity.badRequest().body(problem);
	}

	protected static ProblemDetail problem(HttpStatus status, String title, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setTitle(title);
		return problem;
	}
}
