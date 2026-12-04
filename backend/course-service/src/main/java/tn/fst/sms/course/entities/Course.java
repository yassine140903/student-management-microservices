package tn.fst.sms.course.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/** A course of the curriculum (for example GL501). Enrollments live in enrollment-service and refer to it by id. */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_course_code", columnNames = "code"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class Course {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long idCourse;

	@Column(nullable = false, length = 100)
	private String name;

	/** Unique, stored upper-case, e.g. {@code GL501}. */
	@Column(nullable = false, length = 20)
	private String code;

	/** Number of credits (ECTS). */
	private int credit;

	@Column(length = 1000)
	private String description;
}
