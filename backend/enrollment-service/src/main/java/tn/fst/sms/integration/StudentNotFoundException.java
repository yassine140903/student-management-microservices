package tn.fst.sms.integration;

import tn.fst.sms.web.NotFoundException;

public class StudentNotFoundException extends NotFoundException {

	public StudentNotFoundException(Long studentId, Throwable cause) {
		super("Student not found with id: " + studentId, cause);
	}
}
