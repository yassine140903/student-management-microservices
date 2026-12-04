package tn.fst.sms.department.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.exceptions.DepartmentInUseException;
import tn.fst.sms.department.exceptions.DepartmentNotFoundException;
import tn.fst.sms.department.exceptions.DuplicateDepartmentNameException;
import tn.fst.sms.department.repositories.DepartmentRepository;
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.repositories.StudentRepository;

/** Ported from the monolith's DepartmentServiceImplTest: real service, real repository, H2 (profile test). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DepartmentServiceNoMockTest {

	@Autowired
	private IDepartmentService departmentService;

	@Autowired
	private DepartmentRepository departmentRepository;

	@Autowired
	private StudentRepository studentRepository;

	@Test
	void createDepartmentShouldPersistDepartmentWithGeneratedId() {
		Department saved = departmentService.createDepartment(createDepartment("Computer Science", "Block A"));

		assertNotNull(saved.getIdDepartment());
		assertTrue(departmentRepository.existsById(saved.getIdDepartment()));
		assertEquals("Computer Science", saved.getName());
		assertEquals("Block A", saved.getLocation());
	}

	@Test
	void getDepartmentByIdShouldReturnExpectedDepartment() {
		Department saved = departmentService.createDepartment(createDepartment("Mathematics", "Block B"));

		Department found = departmentService.getDepartmentById(saved.getIdDepartment());

		assertEquals(saved.getIdDepartment(), found.getIdDepartment());
		assertEquals("Mathematics", found.getName());
	}

	@Test
	void updateDepartmentShouldChangeTheStoredRow() {
		Department saved = departmentService.createDepartment(createDepartment("Physics", "Block C"));

		departmentService.updateDepartment(saved.getIdDepartment(), createDepartment("Applied Physics", "Research Center"));

		Department persisted = departmentService.getDepartmentById(saved.getIdDepartment());
		assertEquals("Applied Physics", persisted.getName());
		assertEquals("Research Center", persisted.getLocation());
	}

	@Test
	void duplicateNameIsRefusedIgnoringCase() {
		departmentService.createDepartment(createDepartment("Chemistry", "Block D"));

		assertThrows(DuplicateDepartmentNameException.class,
				() -> departmentService.createDepartment(createDepartment("chemistry", "Block E")));
	}

	@Test
	void deleteDepartmentShouldRemoveDepartment() {
		Department saved = departmentService.createDepartment(createDepartment("Biology", "Block E"));
		Long id = saved.getIdDepartment();

		departmentService.deleteDepartment(id);

		assertFalse(departmentRepository.existsById(id));
		assertThrows(DepartmentNotFoundException.class, () -> departmentService.getDepartmentById(id));
	}

	@Test
	void deleteDepartmentWithStudentsIsRefused() {
		Department saved = departmentService.createDepartment(createDepartment("Geology", "Block F"));
		studentRepository.save(new Student(null, "Amina", "Ben Ali", "amina.geo@example.test", null, null, null, saved));

		assertThrows(DepartmentInUseException.class, () -> departmentService.deleteDepartment(saved.getIdDepartment()));
		assertTrue(departmentRepository.existsById(saved.getIdDepartment()));
	}

	private static Department createDepartment(String name, String location) {
		return new Department(null, name, location, "111222333", "Dr Smith");
	}
}
