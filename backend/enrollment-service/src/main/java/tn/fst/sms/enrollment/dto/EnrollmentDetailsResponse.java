package tn.fst.sms.enrollment.dto;

import java.time.LocalDate;

import tn.fst.sms.enrollment.entities.Status;
import tn.fst.sms.integration.CourseSummary;
import tn.fst.sms.integration.StudentSummary;

/** {@code GET /enrollments/{id}/details}: the enrollment with the student and the course as their services return them. */
public record EnrollmentDetailsResponse(
		Long idEnrollment,
		LocalDate enrollmentDate,
		Double grade,
		Status status,
		StudentSummary student,
		CourseSummary course,
		boolean degraded) {
}
