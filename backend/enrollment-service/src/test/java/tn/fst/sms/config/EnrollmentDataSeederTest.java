package tn.fst.sms.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tn.fst.sms.config.EnrollmentDataSeeder.EnrollmentSeed;
import tn.fst.sms.enrollment.entities.Enrollment;
import tn.fst.sms.enrollment.entities.Status;
import tn.fst.sms.enrollment.repositories.EnrollmentRepository;
import tn.fst.sms.integration.CourseSummary;
import tn.fst.sms.integration.ResilientCourseClient;
import tn.fst.sms.integration.ResilientStudentClient;
import tn.fst.sms.integration.StudentSummary;
import tn.fst.sms.web.DependencyUnavailableException;

class EnrollmentDataSeederTest {

	private static final Map<String, StudentSummary> STUDENTS =
			Map.of("amina@fst.test", new StudentSummary(4L, "Amina", "Ben Ali", "amina@fst.test", null, null));
	private static final Map<String, CourseSummary> COURSES =
			Map.of("GL501", new CourseSummary(9L, "GL501", "Architecture des composants", 4));

	@Test
	void resolvesEmailsAndCodesToIds() {
		List<Enrollment> enrollments = EnrollmentDataSeeder.resolve(
				List.of(new EnrollmentSeed("amina@fst.test", "GL501", "2025-09-16", 16.5, Status.COMPLETED)),
				STUDENTS, COURSES);

		assertThat(enrollments).singleElement().satisfies(e -> {
			assertThat(e.getStudentId()).isEqualTo(4L);
			assertThat(e.getCourseId()).isEqualTo(9L);
			assertThat(e.getEnrollmentDate()).isEqualTo(LocalDate.of(2025, 9, 16));
			assertThat(e.getStatus()).isEqualTo(Status.COMPLETED);
		});
	}

	@Test
	void anUnknownReferenceMeansTheOtherServiceIsNotSeededYet() {
		assertThatThrownBy(() -> EnrollmentDataSeeder.resolve(
				List.of(new EnrollmentSeed("amina@fst.test", "GL999", "2025-09-16", null, Status.ACTIVE)),
				STUDENTS, COURSES))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("GL999");
	}

	private final EnrollmentRepository repository = mock(EnrollmentRepository.class);
	private final ResilientStudentClient studentClient = mock(ResilientStudentClient.class);
	private final ResilientCourseClient courseClient = mock(ResilientCourseClient.class);
	private final EnrollmentDataSeeder seeder =
			new EnrollmentDataSeeder(repository, studentClient, courseClient, true, 0);

	@Test
	void doesNothingWhenEnrollmentsAlreadyExist() throws Exception {
		// A seeded student deleted later must not make every restart fail.
		when(repository.count()).thenReturn(3L);

		seeder.run(null);

		verify(studentClient, never()).getStudents();
		verify(repository, never()).save(any());
	}

	@Test
	void givesUpWithoutFailingTheStartupWhenTheOtherServicesStayDown() {
		when(studentClient.getStudents())
				.thenThrow(new DependencyUnavailableException("student-service", new RuntimeException("down")));

		assertThatCode(() -> seeder.run(null)).doesNotThrowAnyException();

		verify(studentClient, times(20)).getStudents();
		verify(repository, never()).save(any());
	}

	@Test
	void doesNothingWhenSeedingIsOff() throws Exception {
		new EnrollmentDataSeeder(repository, studentClient, courseClient, false, 0).run(null);

		verifyNoInteractions(repository, studentClient, courseClient);
	}

	@Test
	void waitsForTheOtherServicesThenSavesEverySeedOnce() throws Exception {
		List<EnrollmentSeed> seeds = JsonMapper.builder().build().readValue(
				new ClassPathResource("seed/enrollments.json").getInputStream(),
				new TypeReference<List<EnrollmentSeed>>() {});
		List<StudentSummary> students = seeds.stream().map(EnrollmentSeed::studentEmail).distinct()
				.map(email -> new StudentSummary((long) email.hashCode(), "First", "Last", email, null, null)).toList();
		List<CourseSummary> courses = seeds.stream().map(EnrollmentSeed::courseCode).distinct()
				.map(code -> new CourseSummary((long) code.hashCode(), code, "Course", 4)).toList();
		// First attempt: course-service has not seeded yet. Second attempt: everything is there.
		when(studentClient.getStudents()).thenReturn(students);
		when(courseClient.getCourses()).thenReturn(List.of(), courses);
		// One enrollment of the file is already in the table.
		when(repository.existsByStudentIdAndCourseIdAndEnrollmentDate(any(), any(), any())).thenReturn(true, false);

		seeder.run(null);

		verify(courseClient, times(2)).getCourses();
		verify(repository, times(seeds.size() - 1)).save(any(Enrollment.class));
	}
}
