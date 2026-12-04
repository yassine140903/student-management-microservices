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
 * Calls course-service through Feign with Retry (3 attempts, 500 ms apart) and a CircuitBreaker, both named
 * {@code courseClient} in config-repo/enrollment-service.yml. A missing course stays a 404; any other
 * failure (after the retries, or at once while the circuit is open) becomes a 503.
 */
@Service
@Slf4j
public class ResilientCourseClient {

	static final String SERVICE = "course-service";

	private final CourseClient courseClient;
	private final MisroutedCourseClient misroutedCourseClient;
	private final ObjectProvider<ChaosState> chaosState;

	public ResilientCourseClient(CourseClient courseClient, MisroutedCourseClient misroutedCourseClient,
			ObjectProvider<ChaosState> chaosState) {
		this.courseClient = courseClient;
		this.misroutedCourseClient = misroutedCourseClient;
		this.chaosState = chaosState;
	}

	@Retry(name = "courseClient", fallbackMethod = "getCourseFallback")
	@CircuitBreaker(name = "courseClient")
	public CourseSummary getCourse(Long courseId) {
		return client().getCourse(courseId);
	}

	@Retry(name = "courseClient", fallbackMethod = "getCoursesFallback")
	@CircuitBreaker(name = "courseClient")
	public List<CourseSummary> getCourses() {
		return client().getCourses();
	}

	private CourseClient client() {
		ChaosState state = chaosState.getIfAvailable();
		return state != null && state.get().misroute() ? misroutedCourseClient : courseClient;
	}

	private CourseSummary getCourseFallback(Long courseId, Throwable cause) {
		if (cause instanceof FeignException.NotFound) {
			throw new CourseNotFoundException(courseId, cause);
		}
		log.warn("{} unavailable while reading course {}: {}", SERVICE, courseId, cause.toString());
		throw new DependencyUnavailableException(SERVICE, cause);
	}

	private List<CourseSummary> getCoursesFallback(Throwable cause) {
		log.warn("{} unavailable while listing courses: {}", SERVICE, cause.toString());
		throw new DependencyUnavailableException(SERVICE, cause);
	}
}
