package tn.fst.sms.course.services;

import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.fst.sms.course.entities.Course;
import tn.fst.sms.course.exceptions.CourseNotFoundException;
import tn.fst.sms.course.exceptions.DuplicateCourseCodeException;
import tn.fst.sms.course.repositories.CourseRepository;

@Service
@Slf4j
@Transactional
public class CourseService implements ICourseService {

	private final CourseRepository courseRepository;

	public CourseService(CourseRepository courseRepository) {
		this.courseRepository = courseRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public List<Course> getAllCourses() {
		List<Course> courses = courseRepository.findAll(Sort.by("code"));
		log.debug("Found {} courses", courses.size());
		return courses;
	}

	@Override
	@Transactional(readOnly = true)
	public Course getCourseById(Long idCourse) {
		return courseRepository.findById(idCourse).orElseThrow(() -> new CourseNotFoundException(idCourse));
	}

	@Override
	public Course createCourse(Course course) {
		if (courseRepository.existsByCodeIgnoreCase(course.getCode())) {
			throw new DuplicateCourseCodeException(course.getCode());
		}
		course.setIdCourse(null);
		Course saved = courseRepository.save(course);
		log.info("Created course {} ({})", saved.getIdCourse(), saved.getCode());
		return saved;
	}

	@Override
	public Course updateCourse(Long idCourse, Course changes) {
		Course course = getCourseById(idCourse);
		if (courseRepository.existsByCodeIgnoreCaseAndIdCourseNot(changes.getCode(), idCourse)) {
			throw new DuplicateCourseCodeException(changes.getCode());
		}
		course.setName(changes.getName());
		course.setCode(changes.getCode());
		course.setCredit(changes.getCredit());
		course.setDescription(changes.getDescription());
		Course saved = courseRepository.save(course);
		log.info("Updated course {}", idCourse);
		return saved;
	}

	@Override
	public void deleteCourse(Long idCourse) {
		if (!courseRepository.existsById(idCourse)) {
			throw new CourseNotFoundException(idCourse);
		}
		courseRepository.deleteById(idCourse);
		log.info("Deleted course {}", idCourse);
	}
}
