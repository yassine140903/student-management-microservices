package tn.fst.sms.student.entities;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import tn.fst.sms.department.entities.Department;

/**
 * A student, attached to at most one department (same database). Enrollments are owned by
 * enrollment-service, which refers to a student by id only.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_student_email", columnNames = "email"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class Student {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long idStudent;

	@Column(nullable = false, length = 100)
	private String firstName;

	@Column(nullable = false, length = 100)
	private String lastName;

	@Column(nullable = false)
	private String email;

	private String phone;

	private LocalDate dateOfBirth;

	private String address;

	@ManyToOne
	private Department department;
}
