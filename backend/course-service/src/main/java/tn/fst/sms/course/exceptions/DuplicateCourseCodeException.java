package tn.fst.sms.course.exceptions;

import tn.fst.sms.web.ConflictException;

public class DuplicateCourseCodeException extends ConflictException {

	public DuplicateCourseCodeException(String code) {
		super("A course with code " + code + " already exists");
	}
}
