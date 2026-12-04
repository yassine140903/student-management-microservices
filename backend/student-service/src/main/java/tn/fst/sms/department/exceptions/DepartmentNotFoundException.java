package tn.fst.sms.department.exceptions;

import tn.fst.sms.web.NotFoundException;

public class DepartmentNotFoundException extends NotFoundException {

	public DepartmentNotFoundException(Long idDepartment) {
		super("Department not found with id: " + idDepartment);
	}
}
