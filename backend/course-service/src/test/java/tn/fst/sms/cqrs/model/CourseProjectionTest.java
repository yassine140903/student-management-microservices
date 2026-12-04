package tn.fst.sms.cqrs.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import tn.fst.sms.cqrs.events.CourseCreatedEvent;
import tn.fst.sms.cqrs.events.CourseUpdatedEvent;
import tn.fst.sms.cqrs.queries.FindAllCoursesQuery;
import tn.fst.sms.cqrs.queries.FindCourseQuery;

/** The read side: events update the view table, queries read it. */
@ExtendWith(MockitoExtension.class)
class CourseProjectionTest {

	@Mock
	private CourseViewRepository repository;

	@InjectMocks
	private CourseProjection projection;

	@Test
	void createdEventInsertsAView() {
		projection.on(new CourseCreatedEvent("c1", "GL501", "Architecture des composants", 4, "Microservices"));

		ArgumentCaptor<CourseView> saved = ArgumentCaptor.forClass(CourseView.class);
		verify(repository).save(saved.capture());
		assertThat(saved.getValue().getCourseId()).isEqualTo("c1");
		assertThat(saved.getValue().getCode()).isEqualTo("GL501");
		assertThat(saved.getValue().getCredit()).isEqualTo(4);
	}

	@Test
	void updatedEventChangesTheExistingView() {
		CourseView view = new CourseView("c1", "GL501", "Architecture des composants", 4, null);
		when(repository.findById("c1")).thenReturn(Optional.of(view));

		projection.on(new CourseUpdatedEvent("c1", "GL501", "Architecture des composants", 5, "CQRS"));

		assertThat(view.getCredit()).isEqualTo(5);
		assertThat(view.getDescription()).isEqualTo("CQRS");
		verify(repository).save(view);
	}

	@Test
	void updatedEventForAnUnknownViewFails() {
		when(repository.findById("nope")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> projection.on(new CourseUpdatedEvent("nope", "X1", "X", 1, null)))
				.isInstanceOf(EntityNotFoundException.class);
	}

	@Test
	void queriesReadTheViewTable() {
		CourseView view = new CourseView("c1", "GL501", "Architecture des composants", 4, null);
		when(repository.findById("c1")).thenReturn(Optional.of(view));
		when(repository.findById("nope")).thenReturn(Optional.empty());
		when(repository.findAll(Sort.by("code"))).thenReturn(List.of(view));

		assertThat(projection.handle(new FindCourseQuery("c1"))).isSameAs(view);
		assertThat(projection.handle(new FindCourseQuery("nope"))).isNull();
		assertThat(projection.handle(new FindAllCoursesQuery())).containsExactly(view);
	}
}
