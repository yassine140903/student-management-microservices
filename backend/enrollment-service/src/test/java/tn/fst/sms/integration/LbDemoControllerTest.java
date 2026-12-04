package tn.fst.sms.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Scenario 3 reads these counts to show that the calls are spread over the instances. */
class LbDemoControllerTest {

	private final StudentInstanceProbe studentProbe = mock(StudentInstanceProbe.class);
	private final CourseInstanceProbe courseProbe = mock(CourseInstanceProbe.class);
	private final LbDemoController controller = new LbDemoController(studentProbe, courseProbe);

	@Test
	void countsWhichStudentInstanceAnsweredEachCall() {
		when(studentProbe.whoami()).thenReturn(Map.of("instanceId", "student-1:8082"),
				Map.of("instanceId", "student-2:8082"));

		Map<String, Object> result = controller.studentCalls(4);

		assertThat(result).containsEntry("service", "student-service").containsEntry("calls", 4);
		assertThat(result.get("answeredBy"))
				.isEqualTo(List.of("student-1:8082", "student-2:8082", "student-2:8082", "student-2:8082"));
		assertThat(result.get("counts")).isEqualTo(Map.of("student-1:8082", 1, "student-2:8082", 3));
	}

	@Test
	void aFailedCallIsCountedAsAnErrorInsteadOfStoppingTheProbe() {
		when(courseProbe.whoami()).thenThrow(new IllegalStateException("no instance"));

		Map<String, Object> result = controller.courseCalls(2);

		assertThat(result).containsEntry("service", "course-service");
		assertThat(result.get("counts")).isEqualTo(Map.of("error: IllegalStateException", 2));
	}

	@Test
	void theNumberOfCallsStaysBetweenOneAndFifty() {
		when(courseProbe.whoami()).thenReturn(Map.of("instanceId", "course-1:8081"));

		assertThat(controller.courseCalls(500)).containsEntry("calls", 50);
		assertThat(controller.courseCalls(0)).containsEntry("calls", 1);
		verify(courseProbe, times(51)).whoami();
	}
}
