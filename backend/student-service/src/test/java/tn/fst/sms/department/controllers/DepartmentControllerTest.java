package tn.fst.sms.department.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.exceptions.DepartmentInUseException;
import tn.fst.sms.department.exceptions.DepartmentNotFoundException;
import tn.fst.sms.department.services.IDepartmentService;

/** Ported from the monolith's DepartmentControllerTest, on the new REST paths. */
@WebMvcTest(DepartmentController.class)
@AutoConfigureMockMvc(addFilters = false)
class DepartmentControllerTest {

	private static final String BODY = """
			{"name": "Informatique", "location": "Bloc A", "phone": "71 000 101", "head": "Pr. Haddad"}
			""";

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private IDepartmentService service;

	@Test
	void lists() throws Exception {
		when(service.getAllDepartments()).thenReturn(List.of(department(1L)));

		mvc.perform(get("/departments"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].idDepartment").value(1))
				.andExpect(jsonPath("$[0].name").value("Informatique"));
	}

	@Test
	void gets() throws Exception {
		when(service.getDepartmentById(1L)).thenReturn(department(1L));

		mvc.perform(get("/departments/1")).andExpect(status().isOk()).andExpect(jsonPath("$.head").value("Pr. Haddad"));
	}

	@Test
	void unknownDepartmentIsA404() throws Exception {
		when(service.getDepartmentById(9L)).thenThrow(new DepartmentNotFoundException(9L));

		mvc.perform(get("/departments/9"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Department not found with id: 9"));
	}

	@Test
	void creates() throws Exception {
		when(service.createDepartment(any(Department.class))).thenReturn(department(5L));

		mvc.perform(post("/departments").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.idDepartment").value(5));
	}

	@Test
	void rejectsACreateWithoutName() throws Exception {
		mvc.perform(post("/departments").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").exists());
	}

	@Test
	void updates() throws Exception {
		when(service.updateDepartment(eq(1L), any(Department.class))).thenReturn(department(1L));

		mvc.perform(put("/departments/1").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isOk());
		verify(service).updateDepartment(eq(1L), any(Department.class));
	}

	@Test
	void deletes() throws Exception {
		mvc.perform(delete("/departments/1")).andExpect(status().isNoContent());
		verify(service).deleteDepartment(1L);
	}

	@Test
	void deletingADepartmentWithStudentsIsA409() throws Exception {
		doThrow(new DepartmentInUseException(2L, 4)).when(service).deleteDepartment(2L);

		mvc.perform(delete("/departments/2"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.title").value("Conflict"));
	}

	private static Department department(Long id) {
		return new Department(id, "Informatique", "Bloc A", "71 000 101", "Pr. Haddad");
	}
}
