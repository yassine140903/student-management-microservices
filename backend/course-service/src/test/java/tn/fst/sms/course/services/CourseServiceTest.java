package tn.fst.sms.course.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import tn.fst.sms.course.entities.Course;
import tn.fst.sms.course.exceptions.CourseNotFoundException;
import tn.fst.sms.course.exceptions.DuplicateCourseCodeException;
import tn.fst.sms.course.repositories.CourseRepository;

@ExtendWith(MockitoExtension.class)
class CourseServiceTest {

	@Mock
	private CourseRepository courseRepository;

	@InjectMocks
	private CourseService courseService;

	@Test
	void listsCoursesOrderedByCode() {
		Course course = course(1L, "GL501");
		when(courseRepository.findAll(Sort.by("code"))).thenReturn(List.of(course));

		assertThat(courseService.getAllCourses()).containsExactly(course);
	}

	@Test
	void createSavesANewCourse() {
		Course course = course(77L, "GL509");
		when(courseRepository.existsByCodeIgnoreCase("GL509")).thenReturn(false);
		when(courseRepository.save(course)).thenReturn(course);

		assertThat(courseService.createCourse(course)).isSameAs(course);
		assertThat(course.getIdCourse()).as("a client cannot choose the id").isNull();
	}

	@Test
	void createRefusesADuplicateCode() {
		when(courseRepository.existsByCodeIgnoreCase("GL501")).thenReturn(true);

		assertThatThrownBy(() -> courseService.createCourse(course(null, "GL501")))
				.isInstanceOf(DuplicateCourseCodeException.class)
				.hasMessage("A course with code GL501 already exists");
		verify(courseRepository, never()).save(any());
	}

	@Test
	void getThrowsWhenTheCourseDoesNotExist() {
		when(courseRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> courseService.getCourseById(99L))
				.isInstanceOf(CourseNotFoundException.class)
				.hasMessage("Course not found with id: 99");
	}

	@Test
	void updateCopiesTheEditableFields() {
		Course existing = course(1L, "GL501");
		Course changes = new Course(null, "Nouveau nom", "GL501", 6, "Nouvelle description");
		when(courseRepository.findById(1L)).thenReturn(Optional.of(existing));
		when(courseRepository.existsByCodeIgnoreCaseAndIdCourseNot("GL501", 1L)).thenReturn(false);
		when(courseRepository.save(existing)).thenReturn(existing);

		Course updated = courseService.updateCourse(1L, changes);

		assertThat(updated.getIdCourse()).isEqualTo(1L);
		assertThat(updated.getName()).isEqualTo("Nouveau nom");
		assertThat(updated.getCredit()).isEqualTo(6);
		assertThat(updated.getDescription()).isEqualTo("Nouvelle description");
	}

	@Test
	void updateRefusesTheCodeOfAnotherCourse() {
		when(courseRepository.findById(1L)).thenReturn(Optional.of(course(1L, "GL501")));
		when(courseRepository.existsByCodeIgnoreCaseAndIdCourseNot("GL502", 1L)).thenReturn(true);

		assertThatThrownBy(() -> courseService.updateCourse(1L, course(null, "GL502")))
				.isInstanceOf(DuplicateCourseCodeException.class);
		verify(courseRepository, never()).save(any());
	}

	@Test
	void deleteRemovesAnExistingCourse() {
		when(courseRepository.existsById(1L)).thenReturn(true);

		courseService.deleteCourse(1L);

		verify(courseRepository).deleteById(1L);
	}

	@Test
	void deleteThrowsWhenTheCourseDoesNotExist() {
		when(courseRepository.existsById(99L)).thenReturn(false);

		assertThatThrownBy(() -> courseService.deleteCourse(99L)).isInstanceOf(CourseNotFoundException.class);
		verify(courseRepository, never()).deleteById(99L);
	}

	private static Course course(Long id, String code) {
		return new Course(id, "Course " + code, code, 4, "Description");
	}
}
