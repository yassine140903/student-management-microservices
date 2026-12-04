package tn.fst.sms.enrollment.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import tn.fst.sms.enrollment.dto.EnrollmentDetailsResponse;
import tn.fst.sms.enrollment.dto.EnrollmentRequest;
import tn.fst.sms.enrollment.dto.EnrollmentResponse;
import tn.fst.sms.enrollment.entities.Enrollment;
import tn.fst.sms.enrollment.entities.Status;
import tn.fst.sms.enrollment.exceptions.AlreadyEnrolledException;
import tn.fst.sms.enrollment.exceptions.EnrollmentNotFoundException;
import tn.fst.sms.enrollment.repositories.EnrollmentRepository;
import tn.fst.sms.integration.CourseNotFoundException;
import tn.fst.sms.integration.CourseSummary;
import tn.fst.sms.integration.ResilientCourseClient;
import tn.fst.sms.integration.ResilientStudentClient;
import tn.fst.sms.integration.StudentNotFoundException;
import tn.fst.sms.integration.StudentSummary;
import tn.fst.sms.web.DependencyUnavailableException;

/** Ported from the monolith's EnrollmentServiceMockitoTest, plus the checks through the other services. */
@ExtendWith(MockitoExtension.class)
class EnrollmentServiceMockitoTest {

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-09-15T08:00:00Z"), ZoneOffset.UTC);
	private static final StudentSummary AMINA = new StudentSummary(1L, "Amina", "Ben Ali", "amina@fst.test", 1L, "Info");
	private static final CourseSummary GL501 = new CourseSummary(2L, "GL501", "Architecture des composants", 4);

	@Mock
	private EnrollmentRepository enrollmentRepository;
	@Mock
	private ResilientStudentClient studentClient;
	@Mock
	private ResilientCourseClient courseClient;

	private EnrollmentService enrollmentService;

	@BeforeEach
	void setUp() {
		enrollmentService = new EnrollmentService(enrollmentRepository, studentClient, courseClient, CLOCK);
	}

	// CREATE
	@Test
	void createEnrollmentChecksBothServicesThenSaves() {
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(2L)).thenReturn(GL501);
		when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(invocation -> {
			Enrollment saved = invocation.getArgument(0);
			saved.setIdEnrollment(10L);
			return saved;
		});

		EnrollmentResponse result = enrollmentService.createEnrollment(new EnrollmentRequest(null, 15.5, null, 1L, 2L));

		assertEquals(10L, result.idEnrollment());
		assertEquals(15.5, result.grade());
		assertEquals(Status.ACTIVE, result.status());
		assertEquals(LocalDate.of(2026, 9, 15), result.enrollmentDate());
		assertEquals("Amina Ben Ali", result.studentName());
		assertEquals("GL501", result.courseCode());
		assertFalse(result.degraded());
	}

	@Test
	void createEnrollmentForAnUnknownStudentSavesNothing() {
		when(studentClient.getStudent(1L)).thenThrow(new StudentNotFoundException(1L, null));

		assertThrows(StudentNotFoundException.class,
				() -> enrollmentService.createEnrollment(new EnrollmentRequest(null, null, null, 1L, 2L)));
		verifyNoInteractions(courseClient);
		verify(enrollmentRepository, never()).save(any());
	}

	@Test
	void createEnrollmentWhileCourseServiceIsDownSavesNothing() {
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(2L)).thenThrow(new DependencyUnavailableException("course-service", null));

		assertThrows(DependencyUnavailableException.class,
				() -> enrollmentService.createEnrollment(new EnrollmentRequest(null, null, null, 1L, 2L)));
		verify(enrollmentRepository, never()).save(any());
	}

	@Test
	void aSecondActiveEnrollmentInTheSameCourseIsRefused() {
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(2L)).thenReturn(GL501);
		when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(1L, 2L, Status.ACTIVE)).thenReturn(true);

		assertThrows(AlreadyEnrolledException.class,
				() -> enrollmentService.createEnrollment(new EnrollmentRequest(null, null, Status.ACTIVE, 1L, 2L)));
		verify(enrollmentRepository, never()).save(any());
	}

	// READ
	@Test
	void getEnrollmentReturnsTheEnrollmentWithNames() {
		when(enrollmentRepository.findById(1L)).thenReturn(Optional.of(enrollment(1L, 12.0, Status.COMPLETED)));
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(2L)).thenReturn(GL501);

		EnrollmentResponse result = enrollmentService.getEnrollment(1L);

		assertEquals(Status.COMPLETED, result.status());
		assertEquals("Architecture des composants", result.courseName());
		assertFalse(result.degraded());
	}

	@Test
	void getEnrollmentDegradesWhenStudentServiceIsDown() {
		when(enrollmentRepository.findById(1L)).thenReturn(Optional.of(enrollment(1L, 12.0, Status.COMPLETED)));
		when(studentClient.getStudent(1L)).thenThrow(new DependencyUnavailableException("student-service", null));
		when(courseClient.getCourse(2L)).thenReturn(GL501);

		EnrollmentResponse result = enrollmentService.getEnrollment(1L);

		assertTrue(result.degraded());
		assertNull(result.studentName());
		assertEquals("GL501", result.courseCode());
	}

	@Test
	void getEnrollmentOfADeletedStudentIsNotDegraded() {
		when(enrollmentRepository.findById(1L)).thenReturn(Optional.of(enrollment(1L, null, Status.ACTIVE)));
		when(studentClient.getStudent(1L)).thenThrow(new StudentNotFoundException(1L, null));
		when(courseClient.getCourse(2L)).thenReturn(GL501);

		EnrollmentResponse result = enrollmentService.getEnrollment(1L);

		assertFalse(result.degraded());
		assertNull(result.studentName());
	}

	@Test
	void getEnrollmentThrowsWhenMissing() {
		when(enrollmentRepository.findById(99L)).thenReturn(Optional.empty());

		EnrollmentNotFoundException exception =
				assertThrows(EnrollmentNotFoundException.class, () -> enrollmentService.getEnrollment(99L));
		assertEquals("Enrollment not found with id: 99", exception.getMessage());
		verifyNoInteractions(studentClient, courseClient);
	}

	@Test
	void listUsesTwoRemoteCallsForAllRowsAndCanFilterByStudent() {
		when(enrollmentRepository.findByStudentId(1L, Sort.by(Sort.Direction.DESC, "enrollmentDate", "idEnrollment")))
				.thenReturn(List.of(enrollment(1L, null, Status.ACTIVE), enrollment(2L, 9.0, Status.FAILED)));
		when(studentClient.getStudents()).thenReturn(List.of(AMINA));
		when(courseClient.getCourses()).thenReturn(List.of(GL501));

		List<EnrollmentResponse> result = enrollmentService.getEnrollments(1L, null);

		assertEquals(2, result.size());
		assertTrue(result.stream().allMatch(r -> "Amina Ben Ali".equals(r.studentName())));
		verify(studentClient, never()).getStudent(any());
	}

	// UPDATE
	@Test
	void updateEnrollmentKeepsTheStoredDateWhenNoneIsSent() {
		Enrollment stored = enrollment(1L, null, Status.ACTIVE);
		when(enrollmentRepository.findById(1L)).thenReturn(Optional.of(stored));
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(2L)).thenReturn(GL501);
		when(enrollmentRepository.save(stored)).thenReturn(stored);

		EnrollmentResponse result =
				enrollmentService.updateEnrollment(1L, new EnrollmentRequest(null, 18.0, Status.COMPLETED, 1L, 2L));

		assertEquals(LocalDate.of(2026, 9, 1), result.enrollmentDate());
		assertEquals(18.0, result.grade());
		assertEquals(Status.COMPLETED, result.status());
	}

	// DELETE
	@Test
	void deleteEnrollmentShouldDelegateToRepository() {
		when(enrollmentRepository.existsById(1L)).thenReturn(true);

		enrollmentService.deleteEnrollment(1L);

		verify(enrollmentRepository).deleteById(1L);
	}

	@Test
	void deleteEnrollmentThrowsWhenMissingAndRethrowsRepositoryFailures() {
		when(enrollmentRepository.existsById(99L)).thenReturn(false);
		assertThrows(EnrollmentNotFoundException.class, () -> enrollmentService.deleteEnrollment(99L));

		RuntimeException failure = new IllegalStateException("database unavailable");
		when(enrollmentRepository.existsById(9L)).thenReturn(true);
		doThrow(failure).when(enrollmentRepository).deleteById(9L);
		assertEquals(failure, assertThrows(RuntimeException.class, () -> enrollmentService.deleteEnrollment(9L)));
	}

	@Test
	void createSavesWhatTheRequestSaid() {
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(2L)).thenReturn(GL501);
		when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(invocation -> invocation.getArgument(0));

		enrollmentService.createEnrollment(
				new EnrollmentRequest(LocalDate.of(2025, 9, 16), 8.0, Status.FAILED, 1L, 2L));

		ArgumentCaptor<Enrollment> saved = ArgumentCaptor.forClass(Enrollment.class);
		verify(enrollmentRepository).save(saved.capture());
		assertEquals(LocalDate.of(2025, 9, 16), saved.getValue().getEnrollmentDate());
		assertEquals(Status.FAILED, saved.getValue().getStatus());
		verify(enrollmentRepository, never()).existsByStudentIdAndCourseIdAndStatus(1L, 2L, Status.ACTIVE);
	}

	private static Enrollment enrollment(Long id, Double grade, Status status) {
		return new Enrollment(id, LocalDate.of(2026, 9, 1), grade, status, 1L, 2L);
	}

	@Test
	void listFilteredByStudentAndCourseWithNoRowCallsNoOtherService() {
		when(enrollmentRepository.findByStudentIdAndCourseId(any(), any(), any(Sort.class))).thenReturn(List.of());

		assertTrue(enrollmentService.getEnrollments(1L, 2L).isEmpty());
		verifyNoInteractions(studentClient, courseClient);
	}

	@Test
	void listIsDegradedWhenCourseServiceIsDown() {
		when(enrollmentRepository.findAll(any(Sort.class))).thenReturn(List.of(enrollment(1L, null, Status.ACTIVE)));
		when(studentClient.getStudents()).thenReturn(List.of(AMINA, AMINA));
		when(courseClient.getCourses()).thenThrow(new DependencyUnavailableException("course-service", null));

		List<EnrollmentResponse> result = enrollmentService.getEnrollments(null, null);

		assertTrue(result.getFirst().degraded());
		assertEquals("Amina Ben Ali", result.getFirst().studentName());
		assertNull(result.getFirst().courseCode());
	}

	@Test
	void detailsGiveTheStudentAndCourseAsTheirServicesReturnThem() {
		when(enrollmentRepository.findById(1L)).thenReturn(Optional.of(enrollment(1L, 12.0, Status.COMPLETED)));
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(2L)).thenReturn(GL501);

		EnrollmentDetailsResponse result = enrollmentService.getEnrollmentDetails(1L);

		assertEquals(AMINA, result.student());
		assertEquals(GL501, result.course());
		assertFalse(result.degraded());
	}

	@Test
	void detailsOfADeletedCourseAreNotDegradedButADownCourseServiceIs() {
		when(enrollmentRepository.findById(1L)).thenReturn(Optional.of(enrollment(1L, null, Status.ACTIVE)));
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(2L)).thenThrow(new CourseNotFoundException(2L, null))
				.thenThrow(new DependencyUnavailableException("course-service", null));

		EnrollmentDetailsResponse deleted = enrollmentService.getEnrollmentDetails(1L);
		assertNull(deleted.course());
		assertFalse(deleted.degraded());

		EnrollmentDetailsResponse down = enrollmentService.getEnrollmentDetails(1L);
		assertNull(down.course());
		assertTrue(down.degraded());
	}

	@Test
	void updateToActiveIsRefusedWhenAnotherActiveEnrollmentExists() {
		Enrollment stored = enrollment(1L, 9.0, Status.FAILED);
		when(enrollmentRepository.findById(1L)).thenReturn(Optional.of(stored));
		when(studentClient.getStudent(1L)).thenReturn(AMINA);
		when(courseClient.getCourse(2L)).thenReturn(GL501);
		when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatusAndIdEnrollmentNot(1L, 2L, Status.ACTIVE, 1L))
				.thenReturn(true);

		EnrollmentRequest request = new EnrollmentRequest(null, null, Status.ACTIVE, 1L, 2L);
		assertThrows(AlreadyEnrolledException.class, () -> enrollmentService.updateEnrollment(1L, request));
		verify(enrollmentRepository, never()).save(any());
	}
}
