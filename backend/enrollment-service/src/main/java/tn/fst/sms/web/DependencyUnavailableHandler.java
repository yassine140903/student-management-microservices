package tn.fst.sms.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 503 when student-service or course-service cannot answer, as an RFC 7807 {@link ProblemDetail} whose
 * {@code service} property names the service. The other errors (404, 409, 400) come from the shared
 * {@link ApiExceptionHandler}.
 */
@RestControllerAdvice
public class DependencyUnavailableHandler {

	@ExceptionHandler(DependencyUnavailableException.class)
	public ProblemDetail handleUnavailable(DependencyUnavailableException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
		problem.setTitle("Service Unavailable");
		problem.setProperty("service", exception.getService());
		return problem;
	}
}
