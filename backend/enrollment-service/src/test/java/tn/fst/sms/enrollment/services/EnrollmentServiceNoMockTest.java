package tn.fst.sms.enrollment.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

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
import tn.fst.sms.integration.CourseClient;
import tn.fst.sms.integration.CourseSummary;
import tn.fst.sms.integration.StudentClient;
import tn.fst.sms.integration.StudentSummary;

/**
 * Ported from the monolith's EnrollmentServiceNoMockTest: real service, repository and H2 (profile test).
 * Only the two Feign clients (the other services) are replaced.
 */
@SpringBootTest
@ActiveProfiles("test")
class EnrollmentServiceNoMockTest {

	@MockitoBean
	StudentClient studentClient;
	@MockitoBean
	CourseClient courseClient;

	@Autowired
	private IEnrollmentService enrollmentService;

	@Autowired
	private EnrollmentRepository enrollmentRepository;

	@BeforeEach
	void otherServicesAnswer() {
		when(studentClient.getStudent(anyLong())).thenAnswer(
				i -> new StudentSummary(i.getArgument(0), "Amina", "Ben Ali", "amina@fst.test", null, null));
		when(courseClient.getCourse(anyLong()))
				.thenAnswer(i -> new CourseSummary(i.getArgument(0), "GL501", "Architecture des composants", 4));
		when(studentClient.getStudents())
				.thenReturn(List.of(new StudentSummary(1L, "Amina", "Ben Ali", "amina@fst.test", null, null)));
		when(courseClient.getCourses()).thenReturn(List.of(new CourseSummary(2L, "GL501", "Architecture", 4)));
	}

	@AfterEach
	void cleanUp() {
		enrollmentRepository.deleteAll();
	}

	// CREATE
	@Test
	void createEnrollmentShouldPersistAndGenerateId() {
		EnrollmentResponse saved = enrollmentService.createEnrollment(
				new EnrollmentRequest(LocalDate.of(2026, 9, 1), 15.5, Status.ACTIVE, 1L, 2L));

		assertNotNull(saved.idEnrollment());
		Enrollment persisted = enrollmentRepository.findById(saved.idEnrollment()).orElseThrow();
		assertEquals(15.5, persisted.getGrade());
		assertEquals(Status.ACTIVE, persisted.getStatus());
		assertEquals(LocalDate.of(2026, 9, 1), persisted.getEnrollmentDate());
	}

	// READ
	@Test
	void getEnrollmentShouldReturnThePersistedEnrollmentWithNames() {
		EnrollmentResponse saved = enrollmentService.createEnrollment(
				new EnrollmentRequest(LocalDate.of(2026, 9, 1), 12.0, Status.COMPLETED, 1L, 2L));

		EnrollmentResponse found = enrollmentService.getEnrollment(saved.idEnrollment());

		assertEquals(saved.idEnrollment(), found.idEnrollment());
		assertEquals(12.0, found.grade());
		assertEquals("Amina Ben Ali", found.studentName());
		assertFalse(found.degraded());
	}

	@Test
	void filtersByCourse() {
		enrollmentService.createEnrollment(new EnrollmentRequest(null, null, null, 1L, 2L));
		enrollmentService.createEnrollment(new EnrollmentRequest(null, null, null, 1L, 3L));

		List<EnrollmentResponse> course2 = enrollmentService.getEnrollments(null, 2L);

		assertEquals(1, course2.size());
		assertEquals("GL501", course2.get(0).courseCode());
	}

	// UPDATE
	@Test
	void updateEnrollmentShouldChangeGradeAndStatus() {
		EnrollmentResponse enrollment = enrollmentService.createEnrollment(
				new EnrollmentRequest(LocalDate.of(2026, 9, 1), 10.0, Status.ACTIVE, 1L, 2L));

		enrollmentService.updateEnrollment(enrollment.idEnrollment(),
				new EnrollmentRequest(null, 18.0, Status.COMPLETED, 1L, 2L));

		Enrollment persisted = enrollmentRepository.findById(enrollment.idEnrollment()).orElseThrow();
		assertEquals(18.0, persisted.getGrade());
		assertEquals(Status.COMPLETED, persisted.getStatus());
		assertEquals(LocalDate.of(2026, 9, 1), persisted.getEnrollmentDate());
	}

	// DELETE
	@Test
	void deleteEnrollmentShouldRemovePersistedEnrollment() {
		EnrollmentResponse enrollment = enrollmentService.createEnrollment(
				new EnrollmentRequest(LocalDate.of(2026, 9, 1), 9.0, Status.DROPPED, 1L, 2L));

		enrollmentService.deleteEnrollment(enrollment.idEnrollment());

		assertFalse(enrollmentRepository.existsById(enrollment.idEnrollment()));
	}
}
