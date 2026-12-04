package tn.fst.sms.student.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.repositories.DepartmentRepository;
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.exceptions.DuplicateEmailException;
import tn.fst.sms.student.exceptions.StudentNotFoundException;
import tn.fst.sms.student.repositories.StudentRepository;

/** Ported from the monolith's StudentServiceNoMockTest: real service and repository on H2 (profile test). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StudentServiceNoMockTest {

	@Autowired
	private IStudentService studentService;

	@Autowired
	private StudentRepository studentRepository;

	@Autowired
	private DepartmentRepository departmentRepository;

	@Test
	void createStudentShouldPersistAndGenerateId() {
		Student saved = studentService.createStudent(createStudent("Amina", "Ben Ali", null));

		assertNotNull(saved.getIdStudent());
		Student persisted = studentRepository.findById(saved.getIdStudent()).orElseThrow();
		assertEquals("Amina", persisted.getFirstName());
		assertEquals("Ben Ali", persisted.getLastName());
	}

	@Test
	void getAllStudentsShouldReturnPersistedStudentsSortedByName() {
		Student first = studentService.createStudent(createStudent("Youssef", "Trabelsi", null));
		Student second = studentService.createStudent(createStudent("Amina", "Ben Ali", null));

		List<Long> ids = studentService.getAllStudents().stream().map(Student::getIdStudent).toList();

		assertEquals(List.of(second.getIdStudent(), first.getIdStudent()), ids);
	}

	@Test
	void getStudentsByDepartmentShouldOnlyReturnThatDepartment() {
		Department informatique = departmentRepository.save(new Department(null, "Informatique", null, null, null));
		Department physique = departmentRepository.save(new Department(null, "Physique", null, null, null));
		Student amina = studentService.createStudent(createStudent("Amina", "Ben Ali", informatique));
		studentService.createStudent(createStudent("Aziz", "Hamdi", physique));

		List<Student> result = studentService.getStudentsByDepartment(informatique.getIdDepartment());

		assertEquals(List.of(amina.getIdStudent()), result.stream().map(Student::getIdStudent).toList());
	}

	@Test
	void getStudentByIdShouldThrowForUnknownId() {
		assertThrows(StudentNotFoundException.class, () -> studentService.getStudentById(Long.MAX_VALUE));
	}

	@Test
	void updateStudentShouldChangeTheStoredRow() {
		Student student = studentService.createStudent(createStudent("Amina", "Ben Ali", null));
		student.setLastName("Mansour");

		Student updated = studentService.updateStudent(student);

		assertEquals(student.getIdStudent(), updated.getIdStudent());
		assertEquals("Mansour", studentRepository.findById(student.getIdStudent()).orElseThrow().getLastName());
	}

	@Test
	void duplicateEmailIsRefused() {
		studentService.createStudent(createStudent("Amina", "Ben Ali", null));

		assertThrows(DuplicateEmailException.class,
				() -> studentService.createStudent(createStudent("Amina", "Ben Ali", null)));
	}

	@Test
	void deleteStudentShouldRemovePersistedStudent() {
		Student student = studentService.createStudent(createStudent("Amina", "Ben Ali", null));

		studentService.deleteStudent(student.getIdStudent());

		assertFalse(studentRepository.existsById(student.getIdStudent()));
		assertTrue(studentRepository.findAll().isEmpty());
	}

	private static Student createStudent(String firstName, String lastName, Department department) {
		Student student = new Student();
		student.setFirstName(firstName);
		student.setLastName(lastName);
		student.setEmail(firstName.toLowerCase() + "." + lastName.toLowerCase().replace(" ", "") + "@example.test");
		student.setDepartment(department);
		return student;
	}
}
