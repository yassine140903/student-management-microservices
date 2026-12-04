package tn.fst.sms.cqrs.api;

import tn.fst.sms.web.NotFoundException;

public class CqrsCourseNotFoundException extends NotFoundException {

	public CqrsCourseNotFoundException(String courseId) {
		super("CQRS course not found with id: " + courseId);
	}
}
