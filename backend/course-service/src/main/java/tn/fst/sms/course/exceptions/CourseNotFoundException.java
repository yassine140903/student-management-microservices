package tn.fst.sms.course.exceptions;

import tn.fst.sms.web.NotFoundException;

public class CourseNotFoundException extends NotFoundException {

	public CourseNotFoundException(Long idCourse) {
		super("Course not found with id: " + idCourse);
	}
}
