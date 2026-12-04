package tn.fst.sms.cqrs.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.CompletableFuture;

import org.axonframework.commandhandling.gateway.CommandGateway;
import org.axonframework.queryhandling.QueryGateway;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.fst.sms.cqrs.commands.CreateCourseCommand;
import tn.fst.sms.cqrs.commands.UpdateCourseCommand;
import tn.fst.sms.cqrs.model.CourseView;
import tn.fst.sms.cqrs.queries.FindCourseQuery;

@WebMvcTest(CourseCommandController.class)
@AutoConfigureMockMvc(addFilters = false)
class CourseCommandControllerTest {

	private static final String BODY = """
			{"code": "gl509", "name": "Projet de fin d'annee", "credit": 6, "description": "PFA"}
			""";

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private CommandGateway commandGateway;

	@MockitoBean
	private QueryGateway queryGateway;

	@Test
	void postSendsACreateCommandAndAnswers202WithTheId() throws Exception {
		mvc.perform(post("/cqrs/courses").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.courseId").isNotEmpty());

		ArgumentCaptor<CreateCourseCommand> command = ArgumentCaptor.forClass(CreateCourseCommand.class);
		verify(commandGateway).sendAndWait(command.capture());
		assertThat(command.getValue().getCode()).isEqualTo("GL509");
		assertThat(command.getValue().getCredit()).isEqualTo(6);
	}

	@Test
	void invalidCommandBodyIsA400AndNoCommandIsSent() throws Exception {
		mvc.perform(post("/cqrs/courses").contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\": \"\", \"name\": \"X\", \"credit\": 0}"))
				.andExpect(status().isBadRequest());

		verify(commandGateway, never()).sendAndWait(any());
	}

	@Test
	void getAnswersFromTheQueryGatewayOrA404() throws Exception {
		when(queryGateway.query(any(FindCourseQuery.class), eq(CourseView.class)))
				.thenAnswer(invocation -> CompletableFuture.completedFuture(
						"c1".equals(((FindCourseQuery) invocation.getArgument(0)).getCourseId())
								? new CourseView("c1", "GL509", "PFA", 6, null)
								: null));

		mvc.perform(get("/cqrs/courses/c1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("GL509"));
		mvc.perform(get("/cqrs/courses/unknown"))
				.andExpect(status().isNotFound());
	}

	@Test
	void putOnAnUnknownIdIsA404AndOnAKnownIdSendsAnUpdateCommand() throws Exception {
		when(queryGateway.query(any(FindCourseQuery.class), eq(CourseView.class)))
				.thenAnswer(invocation -> CompletableFuture.completedFuture(
						"c1".equals(((FindCourseQuery) invocation.getArgument(0)).getCourseId())
								? new CourseView("c1", "GL509", "PFA", 6, null)
								: null));

		mvc.perform(put("/cqrs/courses/unknown").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isNotFound());
		verify(commandGateway, never()).sendAndWait(any());

		mvc.perform(put("/cqrs/courses/c1").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isAccepted());
		verify(commandGateway).sendAndWait(any(UpdateCourseCommand.class));
	}
}
