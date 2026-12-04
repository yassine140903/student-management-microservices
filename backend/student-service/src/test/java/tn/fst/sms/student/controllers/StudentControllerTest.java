package tn.fst.sms.student.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.repositories.DepartmentRepository;
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.exceptions.DuplicateEmailException;
import tn.fst.sms.student.exceptions.StudentNotFoundException;
import tn.fst.sms.student.mappers.StudentMapper;
import tn.fst.sms.student.services.IStudentService;

/** Ported from the monolith's StudentControllerTest, on the new REST paths, with the real mapper. */
@WebMvcTest(StudentController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(StudentMapper.class)
class StudentControllerTest {

	private static final String BODY = """
			{"firstName": "A", "lastName": "B", "email": "a@b.test", "dateOfBirth": "2002-03-14", "departmentId": 4}
			""";

	@Autowired
	MockMvc mvc;

	@MockitoBean
	IStudentService service;

	@MockitoBean
	DepartmentRepository departments;

	@Test
	void lists() throws Exception {
		when(service.getAllStudents()).thenReturn(List.of(student(1L)));

		mvc.perform(get("/students"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].idStudent").value(1))
				.andExpect(jsonPath("$[0].dateOfBirth").value("2002-03-14"))
				.andExpect(jsonPath("$[0].departmentName").value("Informatique"));
	}

	@Test
	void listsOneDepartment() throws Exception {
		when(service.getStudentsByDepartment(4L)).thenReturn(List.of(student(1L)));

		mvc.perform(get("/students").param("departmentId", "4"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
		verify(service, never()).getAllStudents();
	}

	@Test
	void gets() throws Exception {
		when(service.getStudentById(1L)).thenReturn(student(1L));

		mvc.perform(get("/students/1")).andExpect(status().isOk()).andExpect(jsonPath("$.email").value("a@b.test"));
	}

	@Test
	void unknownStudentIsA404() throws Exception {
		when(service.getStudentById(9L)).thenThrow(new StudentNotFoundException(9L));

		mvc.perform(get("/students/9")).andExpect(status().isNotFound());
	}

	@Test
	void creates() throws Exception {
		when(departments.findById(4L)).thenReturn(Optional.of(department()));
		when(service.createStudent(any(Student.class))).thenReturn(student(1L));

		mvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.idStudent").value(1));
	}

	@Test
	void rejectsInvalidCreate() throws Exception {
		mvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON).content("{\"email\": \"not-an-email\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.firstName").exists())
				.andExpect(jsonPath("$.errors.email").exists());
	}

	@Test
	void unknownDepartmentInTheBodyIsA400() throws Exception {
		when(departments.findById(4L)).thenReturn(Optional.empty());

		mvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Department not found with id: 4"));
		verify(service, never()).createStudent(any());
	}

	@Test
	void duplicateEmailIsA409() throws Exception {
		when(departments.findById(4L)).thenReturn(Optional.of(department()));
		when(service.createStudent(any(Student.class))).thenThrow(new DuplicateEmailException("a@b.test"));

		mvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isConflict());
	}

	@Test
	void updates() throws Exception {
		when(service.getStudentById(1L)).thenReturn(student(1L));
		when(departments.findById(4L)).thenReturn(Optional.of(department()));
		when(service.updateStudent(any(Student.class))).thenAnswer(invocation -> invocation.getArgument(0));

		mvc.perform(put("/students/1").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.firstName").value("A"));
	}

	@Test
	void deletes() throws Exception {
		mvc.perform(delete("/students/1")).andExpect(status().isNoContent());
		verify(service).deleteStudent(1L);

		doThrow(new StudentNotFoundException(2L)).when(service).deleteStudent(2L);
		mvc.perform(delete("/students/2")).andExpect(status().isNotFound());
	}

	private static Department department() {
		return new Department(4L, "Informatique", "Bloc A", null, null);
	}

	private static Student student(Long id) {
		return new Student(id, "Amina", "Ben Ali", "a@b.test", null, LocalDate.of(2002, 3, 14), null, department());
	}
}
