package tn.fst.sms.enrollment.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import tn.fst.sms.enrollment.entities.Status;

/**
 * Body of {@code POST /enrollments} and {@code PUT /enrollments/{id}}. Optional fields: the date
 * (default today), the grade (0 to 20) and the status (default ACTIVE).
 */
public record EnrollmentRequest(
		LocalDate enrollmentDate,
		@DecimalMin("0.0") @DecimalMax("20.0") Double grade,
		Status status,
		@NotNull @Positive Long studentId,
		@NotNull @Positive Long courseId) {
}
