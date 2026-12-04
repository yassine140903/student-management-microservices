package tn.fst.sms.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import feign.FeignException;
import feign.Request;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tn.fst.sms.enrollment.dto.EnrollmentRequest;
import tn.fst.sms.enrollment.dto.EnrollmentResponse;
import tn.fst.sms.enrollment.entities.Enrollment;
import tn.fst.sms.enrollment.entities.Status;
import tn.fst.sms.enrollment.repositories.EnrollmentRepository;
import tn.fst.sms.enrollment.services.IEnrollmentService;
import tn.fst.sms.platform.chaos.ChaosState;
import tn.fst.sms.web.DependencyUnavailableException;

/**
 * Runs the real Resilience4j aspects (Retry + CircuitBreaker + fallback) around mocked Feign clients.
 * The settings mirror config-repo/enrollment-service.yml, except a 10 ms wait between attempts.
 */
@SpringBootTest(properties = {
		"sms.chaos.enabled=true",
		"resilience4j.retry.configs.downstream.max-attempts=3",
		"resilience4j.retry.configs.downstream.wait-duration=10ms",
		"resilience4j.retry.configs.downstream.retry-exceptions[0]=feign.RetryableException",
		"resilience4j.retry.configs.downstream.retry-exceptions[1]=feign.FeignException$ServiceUnavailable",
		"resilience4j.retry.configs.downstream.retry-exceptions[2]=feign.FeignException$InternalServerError",
		"resilience4j.retry.configs.downstream.ignore-exceptions[0]=feign.FeignException$NotFound",
		"resilience4j.retry.configs.downstream.ignore-exceptions[1]=io.github.resilience4j.circuitbreaker.CallNotPermittedException",
		"resilience4j.retry.instances.studentClient.base-config=downstream",
		"resilience4j.retry.instances.courseClient.base-config=downstream",
		"resilience4j.circuitbreaker.configs.downstream.sliding-window-size=10",
		"resilience4j.circuitbreaker.configs.downstream.minimum-number-of-calls=5",
		"resilience4j.circuitbreaker.configs.downstream.failure-rate-threshold=50",
		"resilience4j.circuitbreaker.configs.downstream.wait-duration-in-open-state=10s",
		"resilience4j.circuitbreaker.configs.downstream.ignore-exceptions[0]=feign.FeignException$NotFound",
		"resilience4j.circuitbreaker.instances.studentClient.base-config=downstream",
		"resilience4j.circuitbreaker.instances.courseClient.base-config=downstream"
})
@ActiveProfiles("test")
class ResilienceTest {

	private static final Request REQUEST = Request.create(Request.HttpMethod.GET, "http://downstream/x",
			Map.of(), null, StandardCharsets.UTF_8, null);
	private static final StudentSummary AMINA = new StudentSummary(1L, "Amina", "Ben Ali", "amina@fst.test", 1L, "Info");
	private static final CourseSummary GL501 = new CourseSummary(2L, "GL501", "Architecture des composants", 4);

	@MockitoBean
	StudentClient studentClient;
	@MockitoBean
	CourseClient courseClient;
	@MockitoBean
	MisroutedStudentClient misroutedStudentClient;
	@MockitoBean
	MisroutedCourseClient misroutedCourseClient;

	@Autowired
	ResilientStudentClient resilientStudentClient;
	@Autowired
	ResilientCourseClient resilientCourseClient;
	@Autowired
	IEnrollmentService enrollmentService;
	@Autowired
	EnrollmentRepository enrollmentRepository;
	@Autowired
	ChaosState chaosState;
	@Autowired
	CircuitBreakerRegistry circuitBreakerRegistry;

	@BeforeEach
	void resetState() {
		chaosState.reset();
		circuitBreakerRegistry.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
	}

	@AfterEach
	void cleanUp() {
		enrollmentRepository.deleteAll();
		chaosState.reset();
	}

	private static FeignException.ServiceUnavailable unavailable() {
		return new FeignException.ServiceUnavailable("down", REQUEST, null, null);
	}

	@Test
	void studentServiceDownIsRetriedThreeTimesThenBecomes503() {
		when(studentClient.getStudent(7L)).thenThrow(unavailable());

		assertThatThrownBy(() -> resilientStudentClient.getStudent(7L))
				.isInstanceOf(DependencyUnavailableException.class)
				.hasMessage("student-service is temporarily unavailable");
		verify(studentClient, times(3)).getStudent(7L);
	}

	@Test
	void unknownCourseIsNotRetriedAndStaysA404() {
		when(courseClient.getCourse(8L)).thenThrow(new FeignException.NotFound("missing", REQUEST, null, null));

		assertThatThrownBy(() -> resilientCourseClient.getCourse(8L)).isInstanceOf(CourseNotFoundException.class);
		verify(courseClient, times(1)).getCourse(8L);
	}

	@Test
	void courseRecoversWhenALaterAttemptSucceeds() {
		when(courseClient.getCourse(2L)).thenThrow(unavailable()).thenReturn(GL501);

		assertThat(resilientCourseClient.getCourse(2L)).isEqualTo(GL501);
		verify(courseClient, times(2)).getCourse(2L);
	}

	@Test
	void enrollmentReadsDegradeWhenCourseServiceIsDown() {
		enrollmentRepository.save(new Enrollment(null, LocalDate.of(2026, 9, 15), null, Status.ACTIVE, 1L, 2L));
		when(studentClient.getStudents()).thenReturn(List.of(AMINA));
		when(courseClient.getCourses()).thenThrow(unavailable());

		List<EnrollmentResponse> enrollments = enrollmentService.getEnrollments(null, null);

		assertThat(enrollments).hasSize(1);
		assertThat(enrollments.get(0).degraded()).isTrue();
		assertThat(enrollments.get(0).studentName()).isEqualTo("Amina Ben Ali");
		assertThat(enrollments.get(0).courseName()).isNull();
	}

	@Test
	void enrollmentCreationDoesNotDegradeItFailsWith503AndSavesNothing() {
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(anyLong())).thenThrow(unavailable());

		assertThatThrownBy(() -> enrollmentService.createEnrollment(new EnrollmentRequest(null, null, null, 1L, 2L)))
				.isInstanceOf(DependencyUnavailableException.class)
				.hasMessage("course-service is temporarily unavailable");
		assertThat(enrollmentRepository.count()).isZero();
	}

	@Test
	void circuitOpensAfterRepeatedFailuresAndThenFailsWithoutCalling() {
		when(courseClient.getCourse(anyLong())).thenThrow(unavailable());

		// Every attempt counts for the breaker. Call 1: 3 failed attempts. Call 2: attempts 4 and 5 fail, the
		// breaker now has 5 calls at 100 % failure and opens; attempt 6 is refused (CallNotPermitted, not retried).
		for (int i = 0; i < 2; i++) {
			assertThatThrownBy(() -> resilientCourseClient.getCourse(2L))
					.isInstanceOf(DependencyUnavailableException.class);
		}
		assertThat(circuitBreakerRegistry.circuitBreaker("courseClient").getState())
				.isEqualTo(CircuitBreaker.State.OPEN);

		// While OPEN, a call fails at once without reaching course-service.
		assertThatThrownBy(() -> resilientCourseClient.getCourse(2L))
				.isInstanceOf(DependencyUnavailableException.class);
		verify(courseClient, times(5)).getCourse(2L);
	}

	@Test
	void misrouteSwitchSendsCallsToTheMisconfiguredClient() {
		chaosState.set(new ChaosState.Snapshot(ChaosState.Mode.NONE, 0, true));
		when(misroutedStudentClient.getStudent(2L)).thenThrow(unavailable());

		assertThatThrownBy(() -> resilientStudentClient.getStudent(2L))
				.isInstanceOf(DependencyUnavailableException.class);
		verify(misroutedStudentClient, times(3)).getStudent(2L);
		verify(studentClient, never()).getStudent(2L);
	}
}
