package tn.fst.sms.integration;

import java.util.List;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import tn.fst.sms.platform.chaos.ChaosState;
import tn.fst.sms.web.DependencyUnavailableException;

/**
 * Calls student-service through Feign with Retry (3 attempts, 500 ms apart) and a CircuitBreaker, both named
 * {@code studentClient} in config-repo/enrollment-service.yml. A missing student stays a 404; any other
 * failure (after the retries, or at once while the circuit is open) becomes a 503.
 */
@Service
@Slf4j
public class ResilientStudentClient {

	static final String SERVICE = "student-service";

	private final StudentClient studentClient;
	private final MisroutedStudentClient misroutedStudentClient;
	private final ObjectProvider<ChaosState> chaosState;

	public ResilientStudentClient(StudentClient studentClient, MisroutedStudentClient misroutedStudentClient,
			ObjectProvider<ChaosState> chaosState) {
		this.studentClient = studentClient;
		this.misroutedStudentClient = misroutedStudentClient;
		this.chaosState = chaosState;
	}

	@Retry(name = "studentClient", fallbackMethod = "getStudentFallback")
	@CircuitBreaker(name = "studentClient")
	public StudentSummary getStudent(Long studentId) {
		return client().getStudent(studentId);
	}

	@Retry(name = "studentClient", fallbackMethod = "getStudentsFallback")
	@CircuitBreaker(name = "studentClient")
	public List<StudentSummary> getStudents() {
		return client().getStudents();
	}

	private StudentClient client() {
		ChaosState state = chaosState.getIfAvailable();
		return state != null && state.get().misroute() ? misroutedStudentClient : studentClient;
	}

	private StudentSummary getStudentFallback(Long studentId, Throwable cause) {
		if (cause instanceof FeignException.NotFound) {
			throw new StudentNotFoundException(studentId, cause);
		}
		log.warn("{} unavailable while reading student {}: {}", SERVICE, studentId, cause.toString());
		throw new DependencyUnavailableException(SERVICE, cause);
	}

	private List<StudentSummary> getStudentsFallback(Throwable cause) {
		log.warn("{} unavailable while listing students: {}", SERVICE, cause.toString());
		throw new DependencyUnavailableException(SERVICE, cause);
	}
}
