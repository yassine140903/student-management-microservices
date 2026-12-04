package tn.fst.sms.student.exceptions;

import tn.fst.sms.web.ConflictException;

public class DuplicateEmailException extends ConflictException {

	public DuplicateEmailException(String email) {
		super("A student with email " + email + " already exists");
	}
}
