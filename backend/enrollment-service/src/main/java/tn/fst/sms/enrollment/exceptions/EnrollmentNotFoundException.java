package tn.fst.sms.enrollment.exceptions;

import tn.fst.sms.web.NotFoundException;

public class EnrollmentNotFoundException extends NotFoundException {

	public EnrollmentNotFoundException(Long idEnrollment) {
		super("Enrollment not found with id: " + idEnrollment);
	}
}
