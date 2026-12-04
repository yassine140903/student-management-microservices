package tn.fst.sms.integration;

import tn.fst.sms.web.NotFoundException;

public class CourseNotFoundException extends NotFoundException {

	public CourseNotFoundException(Long courseId, Throwable cause) {
		super("Course not found with id: " + courseId, cause);
	}
}
