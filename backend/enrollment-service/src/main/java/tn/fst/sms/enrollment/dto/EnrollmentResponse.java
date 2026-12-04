package tn.fst.sms.enrollment.dto;

import java.time.LocalDate;

import tn.fst.sms.enrollment.entities.Status;

/**
 * An enrollment with the student's and the course's names. {@code degraded = true} means student-service or
 * course-service could not answer: the enrollment is still returned, without those names.
 */
public record EnrollmentResponse(
		Long idEnrollment,
		LocalDate enrollmentDate,
		Double grade,
		Status status,
		Long studentId,
		String studentName,
		Long courseId,
		String courseCode,
		String courseName,
		boolean degraded) {
}
