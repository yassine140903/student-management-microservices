package tn.fst.sms.student.exceptions;

import tn.fst.sms.web.NotFoundException;

public class StudentNotFoundException extends NotFoundException {

	public StudentNotFoundException(Long idStudent) {
		super("Student not found with id: " + idStudent);
	}
}
