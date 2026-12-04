package tn.fst.sms.cqrs.model;

import java.util.List;

import jakarta.persistence.EntityNotFoundException;
import org.axonframework.eventhandling.EventHandler;
import org.axonframework.queryhandling.QueryHandler;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.fst.sms.cqrs.events.CourseCreatedEvent;
import tn.fst.sms.cqrs.events.CourseUpdatedEvent;
import tn.fst.sms.cqrs.queries.FindAllCoursesQuery;
import tn.fst.sms.cqrs.queries.FindCourseQuery;

/**
 * Read side: {@link EventHandler}s keep the {@code cqrs_course_view} table up to date from the events,
 * {@link QueryHandler}s answer the queries from that table.
 */
@Component
public class CourseProjection {

	private final CourseViewRepository repository;

	public CourseProjection(CourseViewRepository repository) {
		this.repository = repository;
	}

	@EventHandler
	@Transactional
	public void on(CourseCreatedEvent event) {
		repository.save(new CourseView(event.getCourseId(), event.getCode(), event.getName(), event.getCredit(),
				event.getDescription()));
	}

	@EventHandler
	@Transactional
	public void on(CourseUpdatedEvent event) {
		CourseView view = repository.findById(event.getCourseId())
				.orElseThrow(() -> new EntityNotFoundException("CQRS course not found with id: " + event.getCourseId()));
		view.update(event.getCode(), event.getName(), event.getCredit(), event.getDescription());
		repository.save(view);
	}

	/** Returns {@code null} when the course is unknown; the REST controller turns that into a 404. */
	@QueryHandler
	public CourseView handle(FindCourseQuery query) {
		return repository.findById(query.getCourseId()).orElse(null);
	}

	@QueryHandler
	public List<CourseView> handle(FindAllCoursesQuery query) {
		return repository.findAll(Sort.by("code"));
	}
}
