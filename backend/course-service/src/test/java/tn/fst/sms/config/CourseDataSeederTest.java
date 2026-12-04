package tn.fst.sms.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tn.fst.sms.course.entities.Course;
import tn.fst.sms.course.repositories.CourseRepository;

/** The demo courses come from seed/courses.json (8 courses); a code already in the table is skipped. */
class CourseDataSeederTest {

	private final CourseRepository repository = mock(CourseRepository.class);

	@Test
	void doesNothingWhenSeedingIsOff() throws Exception {
		new CourseDataSeeder(repository, false).run(null);

		verifyNoInteractions(repository);
	}

	@Test
	void savesEveryCourseOfTheSeedFile() throws Exception {
		new CourseDataSeeder(repository, true).run(null);

		ArgumentCaptor<Course> saved = ArgumentCaptor.forClass(Course.class);
		verify(repository, times(8)).save(saved.capture());
		List<Course> courses = saved.getAllValues();
		assertThat(courses).extracting(Course::getCode).doesNotHaveDuplicates().contains("GL501");
		assertThat(courses).allSatisfy(course -> {
			assertThat(course.getIdCourse()).isNull();
			assertThat(course.getName()).isNotBlank();
			assertThat(course.getCredit()).isPositive();
		});
	}

	@Test
	void skipsTheCodesThatAlreadyExist() throws Exception {
		when(repository.existsByCodeIgnoreCase(anyString())).thenAnswer(call -> "GL501".equals(call.getArgument(0)));

		new CourseDataSeeder(repository, true).run(null);

		verify(repository, times(7)).save(any(Course.class));
	}

	@Test
	void runningAgainCreatesNothing() throws Exception {
		when(repository.existsByCodeIgnoreCase(anyString())).thenReturn(true);

		new CourseDataSeeder(repository, true).run(null);

		verify(repository, never()).save(any(Course.class));
	}
}
