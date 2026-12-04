package tn.fst.sms.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.repositories.DepartmentRepository;
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.repositories.StudentRepository;

/** Demo data from seed/departments.json (4 departments) and seed/students.json (12 students). */
class StudentDataSeederTest {

	private final DepartmentRepository departments = mock(DepartmentRepository.class);
	private final StudentRepository students = mock(StudentRepository.class);

	private void departmentsAreFoundByName() {
		when(departments.findByNameIgnoreCase(anyString()))
				.thenAnswer(call -> Optional.of(new Department(1L, call.getArgument(0), null, null, null)));
	}

	@Test
	void doesNothingWhenSeedingIsOff() throws Exception {
		new StudentDataSeeder(departments, students, false).run(null);

		verifyNoInteractions(departments, students);
	}

	@Test
	void savesTheDepartmentsThenTheStudentsInTheirDepartment() throws Exception {
		departmentsAreFoundByName();

		new StudentDataSeeder(departments, students, true).run(null);

		verify(departments, times(4)).save(any(Department.class));
		ArgumentCaptor<Student> saved = ArgumentCaptor.forClass(Student.class);
		verify(students, times(12)).save(saved.capture());
		assertThat(saved.getAllValues()).extracting(Student::getEmail).doesNotHaveDuplicates();
		assertThat(saved.getAllValues()).allSatisfy(student -> {
			assertThat(student.getDepartment()).isNotNull();
			assertThat(student.getDateOfBirth()).isNotNull();
		});
		assertThat(saved.getAllValues()).extracting(s -> s.getDepartment().getName())
				.containsOnly("Informatique", "Mathematiques", "Physique", "Genie electrique");
	}

	@Test
	void runningAgainCreatesNothing() throws Exception {
		when(departments.existsByNameIgnoreCase(anyString())).thenReturn(true);
		when(students.existsByEmailIgnoreCase(anyString())).thenReturn(true);

		new StudentDataSeeder(departments, students, true).run(null);

		verify(departments, never()).save(any(Department.class));
		verify(students, never()).save(any(Student.class));
	}

	@Test
	void aStudentWhoseDepartmentIsMissingStopsTheSeed() {
		when(departments.findByNameIgnoreCase(anyString())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> new StudentDataSeeder(departments, students, true).run(null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageStartingWith("Seed department not found: ");
	}
}
