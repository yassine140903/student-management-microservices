package tn.fst.sms.enrollment.mappers;

import java.time.Clock;
import java.time.LocalDate;

import tn.fst.sms.enrollment.dto.EnrollmentDetailsResponse;
import tn.fst.sms.enrollment.dto.EnrollmentRequest;
import tn.fst.sms.enrollment.dto.EnrollmentResponse;
import tn.fst.sms.enrollment.entities.Enrollment;
import tn.fst.sms.enrollment.entities.Status;
import tn.fst.sms.integration.CourseSummary;
import tn.fst.sms.integration.StudentSummary;

public final class EnrollmentMapper {

	private EnrollmentMapper() {
	}

	/** Copies the request into {@code target}, with the defaults: today's date and status ACTIVE. */
	public static void applyToEntity(EnrollmentRequest request, Enrollment target, Clock clock) {
		target.setEnrollmentDate(request.enrollmentDate() == null ? LocalDate.now(clock) : request.enrollmentDate());
		target.setGrade(request.grade());
		target.setStatus(request.status() == null ? Status.ACTIVE : request.status());
		target.setStudentId(request.studentId());
		target.setCourseId(request.courseId());
	}

	/** {@code student} / {@code course} may be null: unknown to their service, or the service is down. */
	public static EnrollmentResponse toResponse(Enrollment enrollment, StudentSummary student, CourseSummary course,
			boolean degraded) {
		if (enrollment == null) {
			return null;
		}
		return new EnrollmentResponse(enrollment.getIdEnrollment(), enrollment.getEnrollmentDate(),
				enrollment.getGrade(), enrollment.getStatus(), enrollment.getStudentId(),
				student == null ? null : student.fullName(), enrollment.getCourseId(),
				course == null ? null : course.code(), course == null ? null : course.name(), degraded);
	}

	public static EnrollmentDetailsResponse toDetails(Enrollment enrollment, StudentSummary student,
			CourseSummary course, boolean degraded) {
		return new EnrollmentDetailsResponse(enrollment.getIdEnrollment(), enrollment.getEnrollmentDate(),
				enrollment.getGrade(), enrollment.getStatus(), student, course, degraded);
	}
}
