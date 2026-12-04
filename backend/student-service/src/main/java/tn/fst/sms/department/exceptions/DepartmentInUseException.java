package tn.fst.sms.department.exceptions;

import tn.fst.sms.web.ConflictException;

public class DepartmentInUseException extends ConflictException {

	public DepartmentInUseException(Long idDepartment, long students) {
		super("Department " + idDepartment + " still has " + students + " student(s); move or delete them first");
	}
}
