package tn.fst.sms.student.exceptions;

import tn.fst.sms.web.BadRequestException;

/** The request body names a department that does not exist: the body is wrong, so 400 rather than 404. */
public class UnknownDepartmentException extends BadRequestException {

	public UnknownDepartmentException(Long idDepartment) {
		super("Department not found with id: " + idDepartment);
	}
}
