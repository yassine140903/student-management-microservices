package tn.fst.sms.course.services;

import java.util.List;

import tn.fst.sms.course.entities.Course;

public interface ICourseService {

	List<Course> getAllCourses();

	Course getCourseById(Long idCourse);

	Course createCourse(Course course);

	Course updateCourse(Long idCourse, Course changes);

	void deleteCourse(Long idCourse);
}
