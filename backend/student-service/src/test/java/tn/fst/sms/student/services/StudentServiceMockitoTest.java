package tn.fst.sms.student.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.exceptions.DuplicateEmailException;
import tn.fst.sms.student.exceptions.StudentNotFoundException;
import tn.fst.sms.student.repositories.StudentRepository;

/**
 * Ported from the monolith's StudentServiceMockitoTest. One rule changed on purpose: an unknown id now
 * throws {@link StudentNotFoundException} (answered 404) instead of returning null.
 */
@ExtendWith(MockitoExtension.class)
class StudentServiceMockitoTest {

	private static final Sort BY_NAME = Sort.by("lastName", "firstName");

	@Mock
	private StudentRepository studentRepository;

	@InjectMocks
	private StudentService studentService;

	@Test
	void getAllStudentsShouldReturnRepositoryResults() {
		List<Student> students = List.of(createStudent(1L, "Amina", "Ben Ali"));
		when(studentRepository.findAll(BY_NAME)).thenReturn(students);

		assertEquals(students, studentService.getAllStudents());
		verify(studentRepository).findAll(BY_NAME);
		verifyNoMoreInteractions(studentRepository);
	}

	@Test
	void getStudentsByDepartmentShouldFilterInTheRepository() {
		List<Student> students = List.of(createStudent(1L, "Amina", "Ben Ali"));
		when(studentRepository.findByDepartmentIdDepartment(4L, BY_NAME)).thenReturn(students);

		assertEquals(students, studentService.getStudentsByDepartment(4L));
	}

	@Test
	void getStudentByIdShouldReturnStudentWhenPresent() {
		Student student = createStudent(1L, "Amina", "Ben Ali");
		when(studentRepository.findById(1L)).thenReturn(Optional.of(student));

		assertEquals(student, studentService.getStudentById(1L));
	}

	@Test
	void getStudentByIdShouldThrowWhenMissing() {
		when(studentRepository.findById(99L)).thenReturn(Optional.empty());

		StudentNotFoundException exception =
				assertThrows(StudentNotFoundException.class, () -> studentService.getStudentById(99L));
		assertEquals("Student not found with id: 99", exception.getMessage());
	}

	@Test
	void createStudentShouldReturnSavedStudent() {
		Student student = createStudent(null, "Amina", "Ben Ali");
		Student savedStudent = createStudent(1L, "Amina", "Ben Ali");
		when(studentRepository.existsByEmailIgnoreCase(student.getEmail())).thenReturn(false);
		when(studentRepository.save(student)).thenReturn(savedStudent);

		assertEquals(1L, studentService.createStudent(student).getIdStudent());
		verify(studentRepository).save(student);
	}

	@Test
	void createStudentShouldRefuseADuplicateEmail() {
		Student student = createStudent(null, "Amina", "Ben Ali");
		when(studentRepository.existsByEmailIgnoreCase(student.getEmail())).thenReturn(true);

		assertThrows(DuplicateEmailException.class, () -> studentService.createStudent(student));
		verify(studentRepository, never()).save(any());
	}

	@Test
	void updateStudentShouldRefuseTheEmailOfAnotherStudent() {
		Student student = createStudent(2L, "Amina", "Ben Ali");
		when(studentRepository.existsByEmailIgnoreCaseAndIdStudentNot(student.getEmail(), 2L)).thenReturn(true);

		assertThrows(DuplicateEmailException.class, () -> studentService.updateStudent(student));
		verify(studentRepository, never()).save(any());
	}

	@Test
	void deleteStudentShouldDelegateToRepository() {
		when(studentRepository.existsById(1L)).thenReturn(true);

		studentService.deleteStudent(1L);

		verify(studentRepository).deleteById(1L);
	}

	@Test
	void deleteStudentShouldThrowWhenMissing() {
		when(studentRepository.existsById(1L)).thenReturn(false);

		assertThrows(StudentNotFoundException.class, () -> studentService.deleteStudent(1L));
		verify(studentRepository, never()).deleteById(1L);
	}

	@Test
	void createStudentShouldRethrowRepositoryFailure() {
		Student student = createStudent(null, "Amina", "Ben Ali");
		IllegalStateException failure = new IllegalStateException("database unavailable");
		when(studentRepository.existsByEmailIgnoreCase(student.getEmail())).thenReturn(false);
		when(studentRepository.save(student)).thenThrow(failure);

		assertEquals(failure, assertThrows(IllegalStateException.class, () -> studentService.createStudent(student)));
	}

	@Test
	void rethrowsRepositoryFailuresFromReadsAndDelete() {
		RuntimeException failure = new IllegalStateException("database unavailable");
		when(studentRepository.findAll(BY_NAME)).thenThrow(failure);
		when(studentRepository.findById(99L)).thenThrow(failure);
		when(studentRepository.existsById(99L)).thenReturn(true);
		doThrow(failure).when(studentRepository).deleteById(99L);

		assertEquals(failure, assertThrows(RuntimeException.class, () -> studentService.getAllStudents()));
		assertEquals(failure, assertThrows(RuntimeException.class, () -> studentService.getStudentById(99L)));
		assertEquals(failure, assertThrows(RuntimeException.class, () -> studentService.deleteStudent(99L)));
	}

	private static Student createStudent(Long id, String firstName, String lastName) {
		Student student = new Student();
		student.setIdStudent(id);
		student.setFirstName(firstName);
		student.setLastName(lastName);
		student.setEmail(firstName.toLowerCase() + "@example.test");
		assertNull(student.getDepartment());
		return student;
	}
}
