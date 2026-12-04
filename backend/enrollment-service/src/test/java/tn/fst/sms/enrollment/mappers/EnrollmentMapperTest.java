package tn.fst.sms.enrollment.mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import tn.fst.sms.enrollment.dto.EnrollmentDetailsResponse;
import tn.fst.sms.enrollment.dto.EnrollmentRequest;
import tn.fst.sms.enrollment.dto.EnrollmentResponse;
import tn.fst.sms.enrollment.entities.Enrollment;
import tn.fst.sms.enrollment.entities.Status;
import tn.fst.sms.integration.CourseSummary;
import tn.fst.sms.integration.StudentSummary;

/** Ported from the monolith's EnrollmentMapperTest; student and course are now ids checked through Feign. */
class EnrollmentMapperTest {

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-09-15T08:00:00Z"), ZoneOffset.UTC);

	@Test
	void appliesFieldsAndRelations() {
		LocalDate date = LocalDate.of(2026, 1, 2);
		Enrollment enrollment = new Enrollment();

		EnrollmentMapper.applyToEntity(new EnrollmentRequest(date, 16.0, Status.COMPLETED, 1L, 2L), enrollment, CLOCK);

		assertEquals(date, enrollment.getEnrollmentDate());
		assertEquals(16.0, enrollment.getGrade());
		assertEquals(Status.COMPLETED, enrollment.getStatus());
		assertEquals(1L, enrollment.getStudentId());
		assertEquals(2L, enrollment.getCourseId());
	}

	@Test
	void defaultsToTodayAndActive() {
		Enrollment enrollment = new Enrollment();

		EnrollmentMapper.applyToEntity(new EnrollmentRequest(null, null, null, 1L, 2L), enrollment, CLOCK);

		assertEquals(LocalDate.of(2026, 9, 15), enrollment.getEnrollmentDate());
		assertEquals(Status.ACTIVE, enrollment.getStatus());
		assertNull(enrollment.getGrade());
	}

	@Test
	void responseCarriesTheNamesOrNothingWhenUnknown() {
		Enrollment enrollment = new Enrollment(5L, LocalDate.of(2026, 9, 15), 12.5, Status.COMPLETED, 1L, 2L);
		StudentSummary student = new StudentSummary(1L, "Amina", "Ben Ali", "amina@fst.test", 3L, "Informatique");
		CourseSummary course = new CourseSummary(2L, "GL501", "Architecture des composants", 4);

		EnrollmentResponse full = EnrollmentMapper.toResponse(enrollment, student, course, false);
		assertEquals("Amina Ben Ali", full.studentName());
		assertEquals("GL501", full.courseCode());
		assertEquals("Architecture des composants", full.courseName());
		assertFalse(full.degraded());

		EnrollmentResponse degraded = EnrollmentMapper.toResponse(enrollment, null, null, true);
		assertEquals(1L, degraded.studentId());
		assertNull(degraded.studentName());
		assertNull(degraded.courseName());
		assertTrue(degraded.degraded());
		assertNull(EnrollmentMapper.toResponse(null, null, null, false));

		EnrollmentDetailsResponse details = EnrollmentMapper.toDetails(enrollment, student, course, false);
		assertEquals(student, details.student());
		assertEquals(course, details.course());
	}
}
