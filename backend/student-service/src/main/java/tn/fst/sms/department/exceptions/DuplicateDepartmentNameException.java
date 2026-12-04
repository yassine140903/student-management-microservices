package tn.fst.sms.department.exceptions;

import tn.fst.sms.web.ConflictException;

public class DuplicateDepartmentNameException extends ConflictException {

	public DuplicateDepartmentNameException(String name) {
		super("A department named " + name + " already exists");
	}
}
