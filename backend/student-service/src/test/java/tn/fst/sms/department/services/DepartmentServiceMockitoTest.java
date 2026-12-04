package tn.fst.sms.department.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.exceptions.DepartmentInUseException;
import tn.fst.sms.department.exceptions.DepartmentNotFoundException;
import tn.fst.sms.department.exceptions.DuplicateDepartmentNameException;
import tn.fst.sms.department.repositories.DepartmentRepository;
import tn.fst.sms.student.repositories.StudentRepository;

/** Ported from the monolith's DepartmentServiceMockitoTest, with the new 404 / 409 rules. */
@ExtendWith(MockitoExtension.class)
class DepartmentServiceMockitoTest {

	@Mock
	private DepartmentRepository departmentRepository;

	@Mock
	private StudentRepository studentRepository;

	@InjectMocks
	private DepartmentService departmentService;

	@Test
	void createDepartmentShouldReturnSavedDepartment() {
		Department department = createDepartment(null, "Computer Science", "Block A", "111222333", "Dr Smith");
		Department savedDepartment = createDepartment(1L, "Computer Science", "Block A", "111222333", "Dr Smith");
		when(departmentRepository.existsByNameIgnoreCase("Computer Science")).thenReturn(false);
		when(departmentRepository.save(department)).thenReturn(savedDepartment);

		Department result = departmentService.createDepartment(department);

		assertNotNull(result.getIdDepartment());
		assertEquals(1L, result.getIdDepartment());
		assertEquals("Computer Science", result.getName());
		assertEquals("Block A", result.getLocation());
		verify(departmentRepository).save(department);
	}

	@Test
	void createDepartmentShouldRefuseADuplicateName() {
		when(departmentRepository.existsByNameIgnoreCase("Computer Science")).thenReturn(true);

		assertThrows(DuplicateDepartmentNameException.class, () -> departmentService
				.createDepartment(createDepartment(null, "Computer Science", "Block A", "111222333", "Dr Smith")));
		verify(departmentRepository, never()).save(any());
	}

	@Test
	void getAllDepartmentsShouldReturnRepositoryResultsByName() {
		List<Department> departments = List.of(createDepartment(1L, "Mathematics", "Block B", "222333444", "Dr Brown"));
		when(departmentRepository.findAll(Sort.by("name"))).thenReturn(departments);

		assertEquals(departments, departmentService.getAllDepartments());
	}

	@Test
	void getDepartmentByIdShouldReturnExpectedDepartment() {
		Department expected = createDepartment(1L, "Mathematics", "Block B", "222333444", "Dr Brown");
		when(departmentRepository.findById(1L)).thenReturn(Optional.of(expected));

		Department result = departmentService.getDepartmentById(1L);

		assertEquals("Mathematics", result.getName());
		assertEquals("Block B", result.getLocation());
		assertEquals("222333444", result.getPhone());
		assertEquals("Dr Brown", result.getHead());
		verify(departmentRepository).findById(1L);
		verifyNoMoreInteractions(departmentRepository);
	}

	@Test
	void getDepartmentByIdShouldThrowWhenMissing() {
		when(departmentRepository.findById(99L)).thenReturn(Optional.empty());

		DepartmentNotFoundException exception =
				assertThrows(DepartmentNotFoundException.class, () -> departmentService.getDepartmentById(99L));
		assertEquals("Department not found with id: 99", exception.getMessage());
	}

	@Test
	void updateDepartmentShouldCopyTheEditableFields() {
		Department existing = createDepartment(1L, "Physics", "Block C", "333444555", "Dr Taylor");
		Department changes = createDepartment(null, "Applied Physics", "Research Center", "444555666", "Dr Wilson");
		when(departmentRepository.findById(1L)).thenReturn(Optional.of(existing));
		when(departmentRepository.existsByNameIgnoreCaseAndIdDepartmentNot("Applied Physics", 1L)).thenReturn(false);
		when(departmentRepository.save(existing)).thenReturn(existing);

		Department result = departmentService.updateDepartment(1L, changes);

		assertSame(existing, result);
		assertEquals(1L, result.getIdDepartment());
		assertEquals("Applied Physics", result.getName());
		assertEquals("Research Center", result.getLocation());
		assertEquals("444555666", result.getPhone());
		assertEquals("Dr Wilson", result.getHead());
	}

	@Test
	void deleteDepartmentShouldRemoveAnEmptyDepartment() {
		when(departmentRepository.existsById(1L)).thenReturn(true);
		when(studentRepository.countByDepartmentIdDepartment(1L)).thenReturn(0L);

		departmentService.deleteDepartment(1L);

		verify(departmentRepository).deleteById(1L);
	}

	@Test
	void deleteDepartmentShouldRefuseWhileStudentsRemain() {
		when(departmentRepository.existsById(1L)).thenReturn(true);
		when(studentRepository.countByDepartmentIdDepartment(1L)).thenReturn(3L);

		DepartmentInUseException exception =
				assertThrows(DepartmentInUseException.class, () -> departmentService.deleteDepartment(1L));
		assertEquals("Department 1 still has 3 student(s); move or delete them first", exception.getMessage());
		verify(departmentRepository, never()).deleteById(1L);
	}

	@Test
	void deleteDepartmentShouldThrowWhenMissing() {
		when(departmentRepository.existsById(9L)).thenReturn(false);

		assertThrows(DepartmentNotFoundException.class, () -> departmentService.deleteDepartment(9L));
		verify(departmentRepository, never()).deleteById(9L);
	}

	@Test
	void rethrowsRepositoryFailuresFromListAndSave() {
		Department department = createDepartment(null, "CS", "A", "123", "Dr A");
		RuntimeException failure = new IllegalStateException("database unavailable");
		when(departmentRepository.findAll(Sort.by("name"))).thenThrow(failure);
		when(departmentRepository.existsByNameIgnoreCase("CS")).thenReturn(false);
		when(departmentRepository.save(department)).thenThrow(failure);

		assertEquals(failure, assertThrows(RuntimeException.class, () -> departmentService.getAllDepartments()));
		assertEquals(failure, assertThrows(RuntimeException.class, () -> departmentService.createDepartment(department)));
	}

	@Test
	void rethrowsRepositoryFailureFromDelete() {
		RuntimeException failure = new IllegalStateException("database unavailable");
		when(departmentRepository.existsById(9L)).thenReturn(true);
		when(studentRepository.countByDepartmentIdDepartment(9L)).thenReturn(0L);
		doThrow(failure).when(departmentRepository).deleteById(9L);

		assertEquals(failure, assertThrows(RuntimeException.class, () -> departmentService.deleteDepartment(9L)));
	}

	private static Department createDepartment(Long id, String name, String location, String phone, String head) {
		return new Department(id, name, location, phone, head);
	}
}
