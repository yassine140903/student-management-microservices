package tn.fst.sms.student.mappers;

import java.util.Locale;

import org.springframework.stereotype.Component;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.repositories.DepartmentRepository;
import tn.fst.sms.student.dto.StudentRequest;
import tn.fst.sms.student.dto.StudentResponse;
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.exceptions.UnknownDepartmentException;

@Component
public class StudentMapper {

	private final DepartmentRepository departmentRepository;

	public StudentMapper(DepartmentRepository departmentRepository) {
		this.departmentRepository = departmentRepository;
	}

	/** Copies the request into {@code target}; the department id must exist (else 400). */
	public void applyToEntity(StudentRequest request, Student target) {
		target.setFirstName(request.firstName().trim());
		target.setLastName(request.lastName().trim());
		target.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
		target.setPhone(request.phone());
		target.setDateOfBirth(request.dateOfBirth());
		target.setAddress(request.address());
		if (request.departmentId() == null) {
			target.setDepartment(null);
		} else {
			Department department = departmentRepository.findById(request.departmentId())
					.orElseThrow(() -> new UnknownDepartmentException(request.departmentId()));
			target.setDepartment(department);
		}
	}

	public StudentResponse toResponse(Student student) {
		if (student == null) {
			return null;
		}
		Department department = student.getDepartment();
		return new StudentResponse(student.getIdStudent(), student.getFirstName(), student.getLastName(),
				student.getEmail(), student.getPhone(), student.getDateOfBirth(), student.getAddress(),
				department == null ? null : department.getIdDepartment(),
				department == null ? null : department.getName());
	}
}
