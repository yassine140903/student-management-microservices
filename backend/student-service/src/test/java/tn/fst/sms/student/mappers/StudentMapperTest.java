package tn.fst.sms.student.mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.repositories.DepartmentRepository;
import tn.fst.sms.student.dto.StudentRequest;
import tn.fst.sms.student.dto.StudentResponse;
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.exceptions.UnknownDepartmentException;

/** Ported from the monolith's StudentMapperTest. */
@ExtendWith(MockitoExtension.class)
class StudentMapperTest {

	@Mock
	DepartmentRepository departments;

	@InjectMocks
	StudentMapper mapper;

	@Test
	void appliesFieldsAndDepartment() {
		Department department = new Department(4L, "Informatique", null, null, null);
		when(departments.findById(4L)).thenReturn(Optional.of(department));
		StudentRequest request = new StudentRequest("A", "B", "A@B.test", "123", LocalDate.of(2000, 1, 2), "Here", 4L);
		Student student = new Student();

		mapper.applyToEntity(request, student);

		assertEquals("A", student.getFirstName());
		assertEquals("B", student.getLastName());
		assertEquals("a@b.test", student.getEmail(), "emails are stored lower-case");
		assertEquals("123", student.getPhone());
		assertEquals(LocalDate.of(2000, 1, 2), student.getDateOfBirth());
		assertEquals("Here", student.getAddress());
		assertSame(department, student.getDepartment());
		StudentResponse response = mapper.toResponse(student);
		assertEquals(4L, response.departmentId());
		assertEquals("Informatique", response.departmentName());
	}

	@Test
	void rejectsUnknownDepartment() {
		when(departments.findById(4L)).thenReturn(Optional.empty());

		UnknownDepartmentException exception = assertThrows(UnknownDepartmentException.class,
				() -> mapper.applyToEntity(new StudentRequest("A", "B", "a@b.test", null, null, null, 4L), new Student()));
		assertEquals("Department not found with id: 4", exception.getMessage());
	}

	@Test
	void mapsNullDepartmentAndNullStudent() {
		Student student = new Student();
		mapper.applyToEntity(new StudentRequest("A", "B", "a@b.test", null, null, null, null), student);
		assertNull(student.getDepartment());
		assertNull(mapper.toResponse(student).departmentId());
		assertNull(mapper.toResponse(student).departmentName());
		assertNull(mapper.toResponse(null));
	}
}
