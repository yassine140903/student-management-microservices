package tn.fst.sms.enrollment.entities;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * A student's enrollment in a course. Student and course live in other services and other databases,
 * so they are plain ids here (no foreign key): their existence is checked through Feign when saving.
 */
@Entity
@Table(indexes = {
		@Index(name = "ix_enrollment_student", columnList = "studentId"),
		@Index(name = "ix_enrollment_course", columnList = "courseId") })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class Enrollment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long idEnrollment;

	private LocalDate enrollmentDate;

	/** Out of 20; empty until the course is graded. */
	private Double grade;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Status status;

	@Column(nullable = false)
	private Long studentId;

	@Column(nullable = false)
	private Long courseId;
}
