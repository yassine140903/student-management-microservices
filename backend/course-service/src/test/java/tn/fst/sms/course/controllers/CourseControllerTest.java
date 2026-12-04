package tn.fst.sms.course.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.fst.sms.course.entities.Course;
import tn.fst.sms.course.exceptions.CourseNotFoundException;
import tn.fst.sms.course.exceptions.DuplicateCourseCodeException;
import tn.fst.sms.course.services.ICourseService;

@WebMvcTest(CourseController.class)
@AutoConfigureMockMvc(addFilters = false)
class CourseControllerTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private ICourseService courseService;

	@Test
	void listReturnsCourseResponses() throws Exception {
		when(courseService.getAllCourses()).thenReturn(List.of(course(1L, "GL501", "Architecture des composants", 4)));

		mvc.perform(get("/courses"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].idCourse").value(1))
				.andExpect(jsonPath("$[0].code").value("GL501"))
				.andExpect(jsonPath("$[0].name").value("Architecture des composants"))
				.andExpect(jsonPath("$[0].credit").value(4));
	}

	@Test
	void getReturnsOneCourse() throws Exception {
		when(courseService.getCourseById(1L)).thenReturn(course(1L, "GL501", "Architecture des composants", 4));

		mvc.perform(get("/courses/1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("GL501"));
	}

	@Test
	void unknownCourseIsA404ProblemDetail() throws Exception {
		when(courseService.getCourseById(99L)).thenThrow(new CourseNotFoundException(99L));

		mvc.perform(get("/courses/99"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.detail").value("Course not found with id: 99"));
	}

	@Test
	void createReturns201AndNormalisesTheCode() throws Exception {
		when(courseService.createCourse(any(Course.class))).thenAnswer(invocation -> {
			Course saved = invocation.getArgument(0);
			saved.setIdCourse(5L);
			return saved;
		});

		mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON)
						.content(json("Big Data", " gl505 ", 3)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.idCourse").value(5))
				.andExpect(jsonPath("$.code").value("GL505"));
	}

	@Test
	void invalidBodyIsA400WithOneErrorPerField() throws Exception {
		mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON).content(json("", "a b", 0)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").exists())
				.andExpect(jsonPath("$.errors.code").exists())
				.andExpect(jsonPath("$.errors.credit").exists());

		verify(courseService, never()).createCourse(any());
	}

	@Test
	void duplicateCodeIsA409() throws Exception {
		when(courseService.createCourse(any(Course.class))).thenThrow(new DuplicateCourseCodeException("GL501"));

		mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON)
						.content(json("Architecture des composants", "GL501", 4)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("A course with code GL501 already exists"));
	}

	@Test
	void updateUsesThePathId() throws Exception {
		when(courseService.updateCourse(eq(1L), any(Course.class)))
				.thenReturn(course(1L, "GL501", "Architecture des composants (v2)", 5));

		mvc.perform(put("/courses/1").contentType(MediaType.APPLICATION_JSON)
						.content(json("Architecture des composants (v2)", "GL501", 5)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.credit").value(5));

		ArgumentCaptor<Course> captor = ArgumentCaptor.forClass(Course.class);
		verify(courseService).updateCourse(eq(1L), captor.capture());
		assertThat(captor.getValue().getName()).isEqualTo("Architecture des composants (v2)");
	}

	@Test
	void deleteReturns204OrA404() throws Exception {
		mvc.perform(delete("/courses/1")).andExpect(status().isNoContent());
		verify(courseService).deleteCourse(1L);

		doThrow(new CourseNotFoundException(2L)).when(courseService).deleteCourse(2L);
		mvc.perform(delete("/courses/2")).andExpect(status().isNotFound());
	}

	private static Course course(Long id, String code, String name, int credit) {
		return new Course(id, name, code, credit, "Description");
	}

	private static String json(String name, String code, int credit) {
		return """
				{"name": "%s", "code": "%s", "credit": %d, "description": "Test"}
				""".formatted(name, code, credit);
	}
}
