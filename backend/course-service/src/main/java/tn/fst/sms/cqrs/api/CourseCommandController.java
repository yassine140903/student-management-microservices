package tn.fst.sms.cqrs.api;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.axonframework.commandhandling.gateway.CommandGateway;
import org.axonframework.messaging.responsetypes.ResponseTypes;
import org.axonframework.queryhandling.QueryGateway;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.fst.sms.cqrs.commands.CreateCourseCommand;
import tn.fst.sms.cqrs.commands.UpdateCourseCommand;
import tn.fst.sms.cqrs.model.CourseView;
import tn.fst.sms.cqrs.queries.FindAllCoursesQuery;
import tn.fst.sms.cqrs.queries.FindCourseQuery;

/**
 * CQRS entry point. Writes send commands through the {@link CommandGateway} (answer 202: the read model
 * is updated asynchronously); reads send queries through the {@link QueryGateway}.
 */
@RestController
@RequestMapping("/cqrs/courses")
@Tag(name = "CQRS courses", description = "Course commands and queries with Axon (event store: Axon Server)")
public class CourseCommandController {

	private final CommandGateway commandGateway;
	private final QueryGateway queryGateway;

	public CourseCommandController(CommandGateway commandGateway, QueryGateway queryGateway) {
		this.commandGateway = commandGateway;
		this.queryGateway = queryGateway;
	}

	@PostMapping
	@Operation(summary = "Send a CreateCourseCommand; returns the new aggregate id")
	public ResponseEntity<Map<String, String>> create(@Valid @RequestBody CourseCommandRequest request) {
		String courseId = UUID.randomUUID().toString();
		commandGateway.sendAndWait(new CreateCourseCommand(courseId, code(request), request.name().trim(),
				request.credit(), request.description()));
		return ResponseEntity.accepted().body(Map.of("courseId", courseId));
	}

	@PutMapping("/{courseId}")
	@Operation(summary = "Send an UpdateCourseCommand (404 if the read model does not know the id)")
	public ResponseEntity<Map<String, String>> update(@PathVariable String courseId,
			@Valid @RequestBody CourseCommandRequest request) {
		find(courseId);
		commandGateway.sendAndWait(new UpdateCourseCommand(courseId, code(request), request.name().trim(),
				request.credit(), request.description()));
		return ResponseEntity.accepted().body(Map.of("courseId", courseId));
	}

	@GetMapping
	@Operation(summary = "FindAllCoursesQuery on the read model")
	public List<CourseView> findAll() {
		return queryGateway.query(new FindAllCoursesQuery(), ResponseTypes.multipleInstancesOf(CourseView.class))
				.join();
	}

	@GetMapping("/{courseId}")
	@Operation(summary = "FindCourseQuery on the read model")
	public CourseView find(@PathVariable String courseId) {
		CourseView view = queryGateway.query(new FindCourseQuery(courseId), CourseView.class).join();
		if (view == null) {
			throw new CqrsCourseNotFoundException(courseId);
		}
		return view;
	}

	private static String code(CourseCommandRequest request) {
		return request.code().trim().toUpperCase(Locale.ROOT);
	}
}
