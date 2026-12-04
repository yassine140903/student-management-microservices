package tn.fst.sms.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Every error a service throws leaves it as an RFC 7807 problem with the right status. */
@WebMvcTest(controllers = ApiExceptionHandlerTest.FailingController.class)
@Import(ApiExceptionHandlerTest.FailingController.class)
class ApiExceptionHandlerTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void notFoundIs404() throws Exception {
		mvc.perform(get("/fail/not-found"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Not Found"))
				.andExpect(jsonPath("$.detail").value("Thing 7 not found"));
	}

	@Test
	void conflictIs409() throws Exception {
		mvc.perform(get("/fail/conflict"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.title").value("Conflict"))
				.andExpect(jsonPath("$.detail").value("Thing already exists"));
	}

	@Test
	void badRequestIs400() throws Exception {
		mvc.perform(get("/fail/bad-request"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.title").value("Bad Request"))
				.andExpect(jsonPath("$.detail").value("Unknown reference 3"));
	}

	@Test
	void invalidBodyIs400WithOneMessagePerField() throws Exception {
		mvc.perform(post("/fail/validate").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.title").value("Validation failed"))
				.andExpect(jsonPath("$.detail").value("Invalid request content: name"))
				.andExpect(jsonPath("$.errors.name").value("must not be blank"));
	}

	@Test
	void databaseDownIs503() throws Exception {
		for (String kind : new String[] { "no-connection", "no-transaction" }) {
			mvc.perform(get("/fail/" + kind))
					.andExpect(status().isServiceUnavailable())
					.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
					.andExpect(jsonPath("$.title").value("Service Unavailable"))
					.andExpect(jsonPath("$.detail").value("The database is temporarily unavailable. Try again in a moment."))
					.andExpect(jsonPath("$.dependency").value("database"));
		}
	}

	@Test
	void otherSpringErrorsKeepTheirStatus() throws Exception {
		mvc.perform(post("/fail/validate").contentType(MediaType.APPLICATION_JSON).content("not json"))
				.andExpect(status().isBadRequest());
	}

	record Body(@NotBlank String name) {
	}

	static class ThingNotFound extends NotFoundException {
		ThingNotFound(long id) {
			super("Thing " + id + " not found", new IllegalStateException("cause"));
		}
	}

	@RestController
	static class FailingController {

		@GetMapping("/fail/{kind}")
		String fail(@PathVariable String kind) {
			switch (kind) {
				case "not-found" -> throw new ThingNotFound(7);
				case "conflict" -> throw new ConflictException("Thing already exists") { };
				case "bad-request" -> throw new BadRequestException("Unknown reference 3") { };
				// What the connection pool and JPA throw while MySQL is down (seen in the course-service logs).
				case "no-connection" -> throw new DataAccessResourceFailureException("Failed to obtain JDBC Connection");
				case "no-transaction" -> throw new CannotCreateTransactionException("Could not open JPA EntityManager");
				default -> {
					return "ok";
				}
			}
		}

		@PostMapping("/fail/validate")
		String validate(@Valid @RequestBody Body body) {
			return body.name();
		}
	}
}
