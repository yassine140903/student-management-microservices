package tn.fst.sms.enrollment.exceptions;

import tn.fst.sms.web.ConflictException;

public class AlreadyEnrolledException extends ConflictException {

	public AlreadyEnrolledException(Long studentId, Long courseId) {
		super("Student " + studentId + " already has an ACTIVE enrollment in course " + courseId);
	}
}
