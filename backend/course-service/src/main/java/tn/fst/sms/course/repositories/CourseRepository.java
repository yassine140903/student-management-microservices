package tn.fst.sms.course.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.fst.sms.course.entities.Course;

public interface CourseRepository extends JpaRepository<Course, Long> {

	boolean existsByCodeIgnoreCase(String code);

	boolean existsByCodeIgnoreCaseAndIdCourseNot(String code, Long idCourse);
}
