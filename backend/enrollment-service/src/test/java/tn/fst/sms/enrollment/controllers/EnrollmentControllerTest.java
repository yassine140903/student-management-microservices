package tn.fst.sms.enrollment.controllers;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.fst.sms.enrollment.dto.EnrollmentDetailsResponse;
import tn.fst.sms.enrollment.dto.EnrollmentRequest;
import tn.fst.sms.enrollment.dto.EnrollmentResponse;
import tn.fst.sms.enrollment.entities.Status;
import tn.fst.sms.enrollment.exceptions.AlreadyEnrolledException;
import tn.fst.sms.enrollment.exceptions.EnrollmentNotFoundException;
import tn.fst.sms.enrollment.services.IEnrollmentService;
import tn.fst.sms.integration.CourseNotFoundException;
import tn.fst.sms.integration.CourseSummary;
import tn.fst.sms.integration.StudentSummary;
import tn.fst.sms.web.DependencyUnavailableException;

/** Ported from the monolith's EnrollmentControllerTest, on the new REST paths and error codes. */
@WebMvcTest(EnrollmentController.class)
@AutoConfigureMockMvc(addFilters = false)
class EnrollmentControllerTest {

	private static final String BODY = """
			{"studentId": 1, "courseId": 2, "grade": 14.5, "status": "COMPLETED", "enrollmentDate": "2025-09-16"}
			""";

	@Autowired
	MockMvc mvc;

	@MockitoBean
	IEnrollmentService service;

	@Test
	void listsWithOptionalFilters() throws Exception {
		when(service.getEnrollments(1L, null)).thenReturn(List.of(response(true)));

		mvc.perform(get("/enrollments").param("studentId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].idEnrollment").value(5))
				.andExpect(jsonPath("$[0].status").value("COMPLETED"))
				.andExpect(jsonPath("$[0].degraded").value(true));
	}

	@Test
	void gets() throws Exception {
		when(service.getEnrollment(5L)).thenReturn(response(false));

		mvc.perform(get("/enrollments/5"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enrollmentDate").value("2025-09-16"))
				.andExpect(jsonPath("$.studentName").value("Amina Ben Ali"));
	}

	@Test
	void getsDetails() throws Exception {
		when(service.getEnrollmentDetails(5L)).thenReturn(new EnrollmentDetailsResponse(5L, LocalDate.of(2025, 9, 16),
				14.5, Status.COMPLETED, new StudentSummary(1L, "Amina", "Ben Ali", "amina@fst.test", 3L, "Info"),
				new CourseSummary(2L, "GL501", "Architecture des composants", 4), false));

		mvc.perform(get("/enrollments/5/details"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.student.email").value("amina@fst.test"))
				.andExpect(jsonPath("$.course.credit").value(4));
	}

	@Test
	void unknownEnrollmentIsA404() throws Exception {
		when(service.getEnrollment(9L)).thenThrow(new EnrollmentNotFoundException(9L));

		mvc.perform(get("/enrollments/9")).andExpect(status().isNotFound());
	}

	@Test
	void creates() throws Exception {
		when(service.createEnrollment(any(EnrollmentRequest.class))).thenReturn(response(false));

		mvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.idEnrollment").value(5));
	}

	@Test
	void rejectsInvalidCreate() throws Exception {
		mvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content("{\"grade\": 25}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.studentId").exists())
				.andExpect(jsonPath("$.errors.courseId").exists())
				.andExpect(jsonPath("$.errors.grade").exists());
		verify(service, never()).createEnrollment(any());
	}

	@Test
	void unknownStatusIsA400() throws Exception {
		mvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON)
						.content("{\"studentId\": 1, \"courseId\": 2, \"status\": \"GRADUATED\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void unknownCourseIsA404() throws Exception {
		when(service.createEnrollment(any(EnrollmentRequest.class))).thenThrow(new CourseNotFoundException(2L, null));

		mvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Course not found with id: 2"));
	}

	@Test
	void dependencyDownIsA503NamingTheService() throws Exception {
		when(service.createEnrollment(any(EnrollmentRequest.class)))
				.thenThrow(new DependencyUnavailableException("course-service", null));

		mvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.service").value("course-service"))
				.andExpect(jsonPath("$.detail").value("course-service is temporarily unavailable"));
	}

	@Test
	void alreadyEnrolledIsA409() throws Exception {
		when(service.createEnrollment(any(EnrollmentRequest.class))).thenThrow(new AlreadyEnrolledException(1L, 2L));

		mvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isConflict());
	}

	@Test
	void updates() throws Exception {
		when(service.updateEnrollment(eq(5L), any(EnrollmentRequest.class))).thenReturn(response(false));

		mvc.perform(put("/enrollments/5").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isOk());
	}

	@Test
	void deletes() throws Exception {
		mvc.perform(delete("/enrollments/5")).andExpect(status().isNoContent());
		verify(service).deleteEnrollment(5L);

		doThrow(new EnrollmentNotFoundException(6L)).when(service).deleteEnrollment(6L);
		mvc.perform(delete("/enrollments/6")).andExpect(status().isNotFound());
	}

	private static EnrollmentResponse response(boolean degraded) {
		return new EnrollmentResponse(5L, LocalDate.of(2025, 9, 16), 14.5, Status.COMPLETED, 1L,
				degraded ? null : "Amina Ben Ali", 2L, degraded ? null : "GL501",
				degraded ? null : "Architecture des composants", degraded);
	}
}
